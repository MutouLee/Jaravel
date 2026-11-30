package app.http.resources;

import java.util.Map;

import app.models.Project;
import net.dobeen.jaravel.api.JsonResource;
import net.dobeen.jaravel.http.Request;

public class ProjectResource extends JsonResource<Project> {

    public ProjectResource(Project project) {
        super(project);
    }

    @Override
    public Map<String, Object> toArray(Request request) {
        return map(request)
                .put("id", model.id)
                .put("tenant_id", model.tenantId)
                .put("name", model.name)
                .put("description", model.description)
                .put("created_at", model.createdAt)
                .build();
    }
}
