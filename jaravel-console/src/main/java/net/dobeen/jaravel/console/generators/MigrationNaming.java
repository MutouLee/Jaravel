package net.dobeen.jaravel.console.generators;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 迁移包名的时间戳段。
 *
 * <p>生成的包形如 {@code database.migrations.m_2026_10_29_143500};
 * 记账名由时间戳与类名组成({@code 2026_10_29_143500_CreatePostsTable}),
 * 迁移的执行顺序由包名里的时间戳决定。
 */
final class MigrationNaming {

    static final String PACKAGE = "database.migrations";

    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("'m_'yyyy_MM_dd_HHmmss");

    private MigrationNaming() {}

    static String timestamp(LocalDateTime time) {
        return time.format(TIMESTAMP);
    }

    static String packageName(LocalDateTime time) {
        return PACKAGE + "." + timestamp(time);
    }
}
