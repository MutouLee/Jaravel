package app.http.requests;

import java.util.Map;

import net.dobeen.jaravel.validation.FormRequest;

public class StoreBookmarkRequest extends FormRequest {

    @Override
    public Map<String, String> rules() {
        return Map.of(
                "url", "required|string|url|max:500",
                "title", "required|string|max:200",
                "notes", "nullable|string|max:2000",
                "tags", "nullable|string|max:200");
    }

    @Override
    public Map<String, String> attributes() {
        return Map.of("url", "链接", "title", "标题", "notes", "备注", "tags", "标签");
    }

    public String url()   { return validated().string("url"); }
    public String title() { return validated().string("title"); }
    public String notes() { return validated().string("notes", null); }
    public String tags()  { return validated().string("tags", null); }
}
