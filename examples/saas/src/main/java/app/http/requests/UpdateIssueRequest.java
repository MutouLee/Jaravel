package app.http.requests;

import java.util.Map;

import net.dobeen.jaravel.validation.FormRequest;

public class UpdateIssueRequest extends FormRequest {

    @Override
    public Map<String, String> rules() {
        return Map.of("status", "required|string|in:open,closed");
    }

    @Override
    public Map<String, String> attributes() {
        return Map.of("status", "状态");
    }

    public String status() {
        return validated().string("status");
    }
}
