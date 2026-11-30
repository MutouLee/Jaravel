package app.http.controllers;

import org.springframework.stereotype.Component;

import app.http.requests.StoreIssueRequest;
import app.http.requests.UpdateIssueRequest;
import app.http.resources.IssueResource;
import app.models.Issue;
import app.models.Issue_;
import app.models.Project;
import app.models.Tenant;
import app.tenancy.TenantContext;
import net.dobeen.jaravel.http.Response;

/**
 * 项目下的 issue。项目与 issue 都经过 GlobalScope,
 * 所以跨租户的 id 在这里自然变成 404。
 */
@Component
public class IssueController {

    public Object index(Long projectId) {
        Project project = project(projectId);
        return IssueResource.collection(
                Issue.query().where(Issue_.projectId, project.id)
                        .orderByKeyDesc().get().toList(),
                IssueResource::new);
    }

    public Response store(Long projectId, StoreIssueRequest form) {
        Project project = project(projectId);
        Tenant tenant = TenantContext.require();

        Issue issue = new Issue();
        issue.tenantId = tenant.id;
        issue.projectId = project.id;
        issue.title = form.title();
        issue.body = form.body();
        issue.status = "open";
        issue.save();

        return Response.json(new IssueResource(issue)).status(201);
    }

    public Object update(Long id, UpdateIssueRequest form) {
        Issue issue = Issue.query().whereKey(id).firstOrFail();
        issue.status = form.status();
        issue.save();
        return new IssueResource(issue);
    }

    private Project project(Long id) {
        return Project.query().whereKey(id).firstOrFail();
    }
}
