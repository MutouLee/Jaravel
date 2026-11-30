package database.migrations.m_2026_11_30_120000;

import net.dobeen.jaravel.migration.Migration;
import net.dobeen.jaravel.migration.schema.Schema;

/**
 * 书签 API 的三张表:用户、API token、书签。
 */
public class CreateApiTables implements Migration {

    @Override
    public void up() {
        Schema.create("users", t -> {
            t.id();
            t.string("name", 80);
            t.string("email").unique();
            t.string("password", 255);
            t.rememberToken();
            t.timestamps();
        });

        Schema.create("personal_access_tokens", t -> {
            t.id();
            t.string("name", 100);
            t.foreignId("user_id").constrained("users").cascadeOnDelete();
            // 库里存 SHA-256;明文只在签发时返回一次。
            t.string("token_hash", 64).unique();
            t.timestamp("expires_at").nullable();
            t.timestamp("last_used_at").nullable();
            t.timestamps();
        });

        Schema.create("bookmarks", t -> {
            t.id();
            t.foreignId("user_id").constrained("users").cascadeOnDelete();
            t.string("url", 500);
            t.string("title", 200);
            t.text("notes").nullable();
            // 示例用逗号分隔的标签,避免再引入一张关联表;
            // 真实应用里这里通常是 tags + bookmark_tag 两张表。
            t.string("tags", 200).nullable();
            t.timestamps();
            t.index("user_id");
        });
    }

    @Override
    public void down() {
        Schema.dropIfExists("bookmarks");
        Schema.dropIfExists("personal_access_tokens");
        Schema.dropIfExists("users");
    }
}
