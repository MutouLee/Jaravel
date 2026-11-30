package app.models;

import java.time.Instant;

import app.tenancy.TenantContext;
import net.dobeen.jaravel.eloquent.annotations.BelongsTo;
import net.dobeen.jaravel.eloquent.annotations.Fillable;
import net.dobeen.jaravel.eloquent.annotations.GlobalScope;
import net.dobeen.jaravel.eloquent.annotations.HasMany;
import net.dobeen.jaravel.eloquent.annotations.Id;
import net.dobeen.jaravel.eloquent.annotations.Model;
import net.dobeen.jaravel.eloquent.query.Query;

/**
 * 租户下的项目。读路径强制带 tenant_id —— 没有租户上下文时直接报错,
 * 而不是悄悄返回全部租户的数据。
 */
@Model
@Fillable({"name", "description"})
@BelongsTo(name = "tenant", target = Tenant.class)
@HasMany(name = "issues", target = Issue.class)
public class Project extends ProjectBase {

    @Id public Long id;
    public Long tenantId;
    public String name;
    public String description;
    public Instant createdAt;
    public Instant updatedAt;

    @GlobalScope
    public static Query<Project> tenant(Query<Project> q) {
        return q.where(Project_.tenantId, TenantContext.require().id);
    }
}
