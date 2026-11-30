package app.http.controllers;

import org.springframework.stereotype.Component;

import app.http.requests.StoreProjectRequest;
import app.http.resources.ProjectResource;
import app.models.Project;
import app.models.Tenant;
import app.tenancy.TenantContext;
import net.dobeen.jaravel.http.Response;

/**
 * 项目。所有读写都在租户中间件之后,GlobalScope 自动带上 tenant_id。
 */
@Component
public class ProjectController {

    public Object index() {
        return ProjectResource.collection(
                Project.query().orderByKeyDesc().get().toList(),
                ProjectResource::new);
    }

    public Response store(StoreProjectRequest form) {
        Tenant tenant = TenantContext.require();

        Project project = new Project();
        project.tenantId = tenant.id;
        project.name = form.name();
        project.description = form.description();
        project.save();

        return Response.json(new ProjectResource(project)).status(201);
    }

    public Object show(Long id) {
        return new ProjectResource(Project.query().whereKey(id).firstOrFail());
    }
}
