package app.http.requests;

import java.util.Map;

import net.dobeen.jaravel.validation.FormRequest;

/**
 * 新建与更新共用同一套规则:示例里唯一的可写字段是标题。
 */
public class TodoRequest extends FormRequest {

    @Override
    public Map<String, String> rules() {
        return Map.of("title", "required|string|max:100");
    }

    @Override
    public Map<String, String> attributes() {
        return Map.of("title", "标题");
    }

    public String title() {
        return validated().string("title");
    }
}
