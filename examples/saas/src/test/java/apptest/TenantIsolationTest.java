package apptest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import app.models.Issue;
import app.models.Issue_;
import app.models.Project;
import app.models.Project_;
import app.models.Tenant;
import app.models.Tenant_;
import database.seeders.DatabaseSeeder;
import net.dobeen.jaravel.testing.FeatureTest;

/**
 * 租户隔离的验收:项目与 issue 都只能看到当前 X-Tenant 的数据,
 * 跨租户 id 得到 404,没有上下文时 GlobalScope fail-closed。
 */
class TenantIsolationTest extends FeatureTest {

    private Tenant tenant(String slug) {
        return Tenant.create(Map.of("name", slug + " 团队", "slug", slug));
    }

    private long project(String tenant, String name) {
        return withHeader("X-Tenant", tenant)
                .postJson("/api/projects", Map.of("name", name))
                .assertCreated()
                .json().at("/data/id").asLong();
    }

    @Test
    @DisplayName("两个租户的项目互相不可见")
    void projectsAreIsolated() {
        tenant("alpha");
        tenant("beta");
        project("alpha", "Alpha 项目");
        project("beta", "Beta 项目");

        withHeader("X-Tenant", "alpha").getJson("/api/projects")
                .assertOk()
                .assertJsonCount(1, "data")
                .assertJsonPath("data.0.name", "Alpha 项目");

        withHeader("X-Tenant", "beta").getJson("/api/projects")
                .assertOk()
                .assertJsonCount(1, "data")
                .assertJsonPath("data.0.name", "Beta 项目");
    }

    @Test
    @DisplayName("issue 归项目与租户:列表隔离,状态可更新")
    void issuesAreIsolatedAndUpdatable() {
        tenant("alpha");
        long projectId = project("alpha", "Alpha 项目");

        long issueId = withHeader("X-Tenant", "alpha")
                .postJson("/api/projects/" + projectId + "/issues",
                        Map.of("title", "首页 500", "body", "复现步骤"))
                .assertCreated()
                .assertJsonPath("data.status", "open")
                .json().at("/data/id").asLong();

        withHeader("X-Tenant", "alpha")
                .getJson("/api/projects/" + projectId + "/issues")
                .assertOk()
                .assertJsonCount(1, "data")
                .assertJsonPath("data.0.title", "首页 500");

        withHeader("X-Tenant", "alpha")
                .patchJson("/api/issues/" + issueId, Map.of("status", "closed"))
                .assertOk()
                .assertJsonPath("data.status", "closed");
    }

    @Test
    @DisplayName("跨租户访问项目 / issue 都是 404")
    void crossTenantIsNotFound() {
        tenant("alpha");
        tenant("beta");
        long projectId = project("alpha", "Alpha 项目");

        withHeader("X-Tenant", "beta")
                .getJson("/api/projects/" + projectId)
                .assertNotFound();

        withHeader("X-Tenant", "beta")
                .getJson("/api/projects/" + projectId + "/issues")
                .assertNotFound();
    }

    @Test
    @DisplayName("缺租户头 400;未知租户 404")
    void missingTenantIsRejected() {
        tenant("alpha");

        getJson("/api/projects").assertStatus(400);
        withHeader("X-Tenant", "nope").getJson("/api/projects").assertNotFound();
    }

    @Test
    @DisplayName("租户列表不需要租户头")
    void tenantListIsPublic() {
        tenant("alpha");

        getJson("/api/tenants").assertOk()
                .assertJsonPath("data.0.slug", "alpha");
    }

    @Test
    @DisplayName("没有租户上下文时 GlobalScope fail-closed")
    void globalScopeFailsClosed() {
        assertThatThrownBy(() -> Project.query().get())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("没有租户上下文");
    }

    @Test
    @DisplayName("Seeder 幂等:2 个租户、4 个项目、8 条 issue")
    void seederIsIdempotent() {
        new DatabaseSeeder().run();
        new DatabaseSeeder().run();

        assertThat(Tenant.query().count()).isEqualTo(2);
        assertThat(Project.query().withoutGlobalScope("tenant").count()).isEqualTo(4);
        assertThat(Issue.query().withoutGlobalScope("tenant").count()).isEqualTo(8);
    }

    @Test
    @DisplayName("Seeder 之后按 X-Tenant 能看到各自的数据")
    void seededDataIsVisiblePerTenant() {
        new DatabaseSeeder().run();

        withHeader("X-Tenant", "alpha").getJson("/api/projects")
                .assertOk()
                .assertJsonCount(2, "data");

        long projectId = Project.query().withoutGlobalScope("tenant")
                .where(Project_.tenantId,
                        Tenant.query().where(Tenant_.slug, "alpha").firstOrFail().id)
                .firstOrFail().id;

        withHeader("X-Tenant", "alpha")
                .getJson("/api/projects/" + projectId + "/issues")
                .assertOk()
                .assertJsonCount(2, "data");
    }

    @Test
    @DisplayName("issue 的 tenant 列与项目一致")
    void issueInheritsProjectTenant() {
        tenant("alpha");
        long projectId = project("alpha", "Alpha 项目");

        withHeader("X-Tenant", "alpha")
                .postJson("/api/projects/" + projectId + "/issues", Map.of("title", "一致性"))
                .assertCreated();

        Issue issue = Issue.query().withoutGlobalScope("tenant")
                .where(Issue_.projectId, projectId).firstOrFail();
        Project project = Project.query().withoutGlobalScope("tenant")
                .whereKey(projectId).firstOrFail();
        assertThat(issue.tenantId).isEqualTo(project.tenantId);
    }
}
