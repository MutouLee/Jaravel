package database.migrations.m_2026_11_30_140000;

import net.dobeen.jaravel.migration.Migration;
import net.dobeen.jaravel.migration.schema.Schema;

/**
 * SaaS issue tracker 的共享库结构:tenants / projects / issues,
 * 两张业务表都带 tenant_id。
 */
public class CreateProjectsAndIssues implements Migration {

    @Override
    public void up() {
        Schema.create("tenants", t -> {
            t.id();
            t.string("name", 80);
            t.string("slug").unique();
            t.timestamps();
        });

        Schema.create("projects", t -> {
            t.id();
            t.foreignId("tenant_id").constrained("tenants").cascadeOnDelete();
            t.string("name", 120);
            t.text("description").nullable();
            t.timestamps();
            t.index("tenant_id");
        });

        Schema.create("issues", t -> {
            t.id();
            t.foreignId("tenant_id").constrained("tenants").cascadeOnDelete();
            t.foreignId("project_id").constrained("projects").cascadeOnDelete();
            t.string("title", 200);
            t.text("body").nullable();
            t.string("status", 20).default_("open");
            t.timestamps();
            t.index("tenant_id");
            t.index("project_id");
        });
    }

    @Override
    public void down() {
        Schema.dropIfExists("issues");
        Schema.dropIfExists("projects");
        Schema.dropIfExists("tenants");
    }
}
