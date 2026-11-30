package database.seeders;

import app.models.Issue;
import app.models.Issue_;
import app.models.Project;
import app.models.Project_;
import app.models.Tenant;
import app.models.Tenant_;
import net.dobeen.jaravel.migration.Seeder;

/**
 * 演示租户与 issue 数据。所有查询显式绕过租户作用域 ——
 * Seeder 运行在请求之外,没有 TenantContext,而 GlobalScope 是
 * fail-closed 的。
 */
public class DatabaseSeeder implements Seeder {

    @Override
    public void run() {
        Tenant alpha = tenant("alpha", "Alpha 团队");
        Tenant beta = tenant("beta", "Beta 团队");

        project(alpha, "官网改版", "让首页更像一个产品");
        project(alpha, "移动端", null);
        project(beta, "数据导入", "从旧系统迁移");
        project(beta, "权限模型", null);
    }

    private Tenant tenant(String slug, String name) {
        return Tenant.query().where(Tenant_.slug, slug).first()
                .orElseGet(() -> Tenant.create(java.util.Map.of("name", name, "slug", slug)));
    }

    private void project(Tenant tenant, String name, String description) {
        Project project = Project.query()
                .withoutGlobalScope("tenant")
                .where(Project_.tenantId, tenant.id)
                .where(Project_.name, name)
                .first()
                .orElse(null);

        if (project == null) {
            project = new Project();
            project.tenantId = tenant.id;
            project.name = name;
            project.description = description;
            project.save();
        }

        if (Issue.query().withoutGlobalScope("tenant")
                .where(Issue_.projectId, project.id).count() == 0) {
            issue(project, "第一条 issue", "来自 Seeder 的演示数据");
            issue(project, "第二条 issue", null);
        }
    }

    private void issue(Project project, String title, String body) {
        Issue issue = new Issue();
        issue.tenantId = project.tenantId;
        issue.projectId = project.id;
        issue.title = title;
        issue.body = body;
        issue.status = "open";
        issue.save();
    }
}
