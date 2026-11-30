package app.models;

import java.time.Instant;

import app.tenancy.TenantContext;
import net.dobeen.jaravel.eloquent.annotations.BelongsTo;
import net.dobeen.jaravel.eloquent.annotations.Fillable;
import net.dobeen.jaravel.eloquent.annotations.GlobalScope;
import net.dobeen.jaravel.eloquent.annotations.Id;
import net.dobeen.jaravel.eloquent.annotations.Model;
import net.dobeen.jaravel.eloquent.query.Query;

/**
 * 项目下的 issue。同样由 {@code @GlobalScope} 强制租户过滤。
 */
@Model
@Fillable({"title", "body", "status"})
@BelongsTo(name = "project", target = Project.class)
@BelongsTo(name = "tenant", target = Tenant.class)
public class Issue extends IssueBase {

    @Id public Long id;
    public Long tenantId;
    public Long projectId;
    public String title;
    public String body;
    public String status;
    public Instant createdAt;
    public Instant updatedAt;

    @GlobalScope
    public static Query<Issue> tenant(Query<Issue> q) {
        return q.where(Issue_.tenantId, TenantContext.require().id);
    }
}
