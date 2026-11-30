package app.http.resources;

import java.util.Map;

import app.models.Issue;
import net.dobeen.jaravel.api.JsonResource;
import net.dobeen.jaravel.http.Request;

public class IssueResource extends JsonResource<Issue> {

    public IssueResource(Issue issue) {
        super(issue);
    }

    @Override
    public Map<String, Object> toArray(Request request) {
        return map(request)
                .put("id", model.id)
                .put("tenant_id", model.tenantId)
                .put("project_id", model.projectId)
                .put("title", model.title)
                .put("body", model.body)
                .put("status", model.status)
                .put("created_at", model.createdAt)
                .build();
    }
}
