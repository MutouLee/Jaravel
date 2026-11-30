package app.http.requests;

import java.util.Map;

import net.dobeen.jaravel.validation.FormRequest;

public class StoreProjectRequest extends FormRequest {

    @Override
    public Map<String, String> rules() {
        return Map.of(
                "name", "required|string|max:120",
                "description", "nullable|string|max:1000");
    }

    @Override
    public Map<String, String> attributes() {
        return Map.of("name", "项目名");
    }

    public String name() { return validated().string("name"); }

    public String description() {
        return validated().stringOptional("description").orElse(null);
    }
}
