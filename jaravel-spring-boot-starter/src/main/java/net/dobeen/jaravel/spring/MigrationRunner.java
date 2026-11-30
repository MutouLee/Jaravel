package net.dobeen.jaravel.spring;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;

import net.dobeen.jaravel.core.config.ConfigRepository;
import net.dobeen.jaravel.database.Connection;
import net.dobeen.jaravel.migration.Migration;
import net.dobeen.jaravel.migration.Migrator;
import net.dobeen.jaravel.migration.Seeder;

/**
 * 发现并执行迁移。
 *
 * <h2>为什么用包扫描而不是让用户给每个迁移加注解</h2>
 * <p>Laravel 的迁移是纯 PHP 类,不需要任何注册动作。要在 Java 里达到同样的
 * 体验,只有两条路:让用户写 {@code @Component}(每个迁移多一行,而且把
 * Spring 带进了本该与框架无关的文件),或者扫描一个**约定包**。
 *
 * <p>选了后者:只扫 {@code database.migrations} 这一个包,范围极小,
 * 不存在「扫整个 classpath」的性能问题,用户的迁移文件里一个框架注解都没有。
 *
 * <h2>默认不自动执行</h2>
 * <p>{@code jaravel.migrate.on-boot} 默认 {@code false}。生产环境里
 * 「启动即改库结构」是危险的 —— 多实例滚动发布时会有两个进程同时改表。
 * 本地开发打开它很方便,所以 {@code app.env=local} 时默认为开。
 */
public class MigrationRunner {

    /** ADR-009 的约定布局 */
    private static final String MIGRATION_PACKAGE = "database.migrations";
    private static final String SEEDER_PACKAGE = "database.seeders";

    private final Connection connection;
    private final ConfigRepository config;

    public MigrationRunner(Connection connection, ConfigRepository config) {
        this.connection = connection;
        this.config = config;
    }

    /** 由 starter 在容器就绪后调用 */
    public void runIfEnabled() {
        if (!enabled()) return;

        List<Migration> migrations = discover();
        if (migrations.isEmpty()) return;

        var migrator = new Migrator(connection);
        var options = new Migrator.Options(false, allowDrift(), false);

        try {
            migrator.migrate(migrations, options);
        } finally {
            // ★ 走 **stderr**,与通道、调度器那两条启动提示一致。
            //
            // 它是「应用正在启动」的诊断信息,不是用户要的某条命令的结果。
            // 打在 stdout 上会污染管道:冷启动那条路上,应用的启动输出
            // 和命令的输出共用一个 stdout,于是
            //   jaravel route:list --json | jq
            // 拿到的第一行是「[jaravel migrate] 没有待执行的迁移。」——
            // jq 直接 parse error。(实测撞到,而 --json 刚实现。)
            migrator.output().forEach(line -> System.err.println("[jaravel migrate] " + line));
        }
    }

    private boolean enabled() {
        return migrationsEnabled(config);
    }

    /**
     * 迁移开关。包内可见:**并行测试会通过系统属性强制打开它**
     * (派生出来的是一个空库,不迁移就只剩「没有表」)。
     */
    static boolean migrationsEnabled(ConfigRepository config) {
        // 系统属性优先:并行测试派生的是空库,每个 fork 必须自己迁移。
        // jaravel test --parallel 会设置它;用户显式给的值优先于这里。
        String forced = System.getProperty("jaravel.migrate.on-boot");
        if (forced != null && !forced.isBlank()) return Boolean.parseBoolean(forced);

        // 本地开发默认开,其它环境必须显式打开
        boolean isLocal = "local".equalsIgnoreCase(config.string("app.env", "production"));
        return config.bool("jaravel.migrate.on-boot", isLocal);
    }

    /**
     * 跑种子数据。
     *
     * <p>默认关闭,**且只在目标表为空时执行** —— 「每次启动都塞一批假数据」
     * 会让本地库在几天后变成垃圾堆。Laravel 用 {@code artisan db:seed} 手动触发,
     * Jaravel 的 CLI 排期在 v0.5,在那之前用这个开关。
     */
    public void seedIfEnabled() {
        if (!config.bool("jaravel.seed.on-boot", false)) return;

        List<Seeder> seeders = discoverSeeders();
        if (seeders.isEmpty()) return;

        var runner = new Seeder.Runner();
        for (Seeder seeder : seeders) {
            runner.run(seeder);
            // 同上:启动期的诊断信息走 stderr,别污染管道
            System.err.println("[jaravel seed] 已执行 " + seeder.getClass().getSimpleName());
        }
    }

    /**
     * public 而不是包可见:{@code db:seed} 命令在 net.dobeen.jaravel.spring.commands 下,
     * 它要的就是这个发现结果(发现本身只能在这里做 —— 它用 Spring 的扫描器)。
     */
    public List<Seeder> discoverSeeders() {
        var provider = new ClassPathScanningCandidateComponentProvider(false);
        provider.addIncludeFilter(new AssignableTypeFilter(Seeder.class));

        var found = new ArrayList<Seeder>();
        for (BeanDefinition definition : provider.findCandidateComponents(SEEDER_PACKAGE)) {
            String className = definition.getBeanClassName();
            if (className == null) continue;
            found.add((Seeder) instantiateAny(className, "Seeder"));
        }
        return found;
    }

    private Object instantiateAny(String className, String kind) {
        try {
            Class<?> type = Class.forName(className);
            var ctor = type.getDeclaredConstructor();
            ctor.setAccessible(true);
            return ctor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(
                    "无法实例化 " + kind + " " + className + ":" + e.getMessage()
                  + "\n  需要一个可访问的无参构造函数。", e);
        }
    }

    private boolean allowDrift() {
        return config.bool("jaravel.migrate.allow-drift", false);
    }

    /** 扫描约定包,实例化全部 {@link Migration} 实现。public:migrate 命令也要它 */
    public List<Migration> discover() {
        var provider = new ClassPathScanningCandidateComponentProvider(false);
        provider.addIncludeFilter(new AssignableTypeFilter(Migration.class));

        var found = new ArrayList<Migration>();
        for (BeanDefinition definition : provider.findCandidateComponents(MIGRATION_PACKAGE)) {
            String className = definition.getBeanClassName();
            if (className == null) continue;
            found.add(instantiate(className));
        }
        return found;
    }

    private Migration instantiate(String className) {
        try {
            return (Migration) instantiateAny(className, "Migration");
        } catch (RuntimeException e) {
            throw new IllegalStateException("""
                    无法实例化迁移 %s:%s
                      迁移类需要一个可访问的无参构造函数。
                      约定:database/migrations/m_2026_10_29_143500/CreateTodosTable.java
                      (时间戳在**包名**上 —— Java 不允许类名以数字开头,
                       见 Migration 的类注释)"""
                    .formatted(className, e.getMessage()), e);
        }
    }
}
