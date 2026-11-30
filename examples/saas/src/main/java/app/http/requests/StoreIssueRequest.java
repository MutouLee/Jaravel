package app.http.requests;

import java.util.Map;

import net.dobeen.jaravel.validation.FormRequest;

public class StoreIssueRequest extends FormRequest {

    @Override
    public Map<String, String> rules() {
        return Map.of(
                "title", "required|string|max:200",
                "body", "nullable|string|max:4000");
    }

    @Override
    public Map<String, String> attributes() {
        return Map.of("title", "标题");
    }

    public String title() { return validated().string("title"); }

    public String body() {
        return validated().stringOptional("body").orElse(null);
    }
}
