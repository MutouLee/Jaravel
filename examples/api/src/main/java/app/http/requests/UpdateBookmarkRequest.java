package app.http.requests;

import java.util.Map;

import app.models.Bookmark;
import net.dobeen.jaravel.validation.FormRequest;

/**
 * PATCH / PUT 的更新请求:所有字段可选,只改传了的那些。
 */
public class UpdateBookmarkRequest extends FormRequest {

    @Override
    public Map<String, String> rules() {
        return Map.of(
                "url", "nullable|string|url|max:500",
                "title", "nullable|string|max:200",
                "notes", "nullable|string|max:2000",
                "tags", "nullable|string|max:200");
    }

    @Override
    public Map<String, String> attributes() {
        return Map.of("url", "链接", "title", "标题", "notes", "备注", "tags", "标签");
    }

    public void applyTo(Bookmark bookmark) {
        var data = validated();
        if (data.has("url"))   bookmark.url = data.string("url");
        if (data.has("title")) bookmark.title = data.string("title");
        if (data.has("notes")) bookmark.notes = data.string("notes", null);
        if (data.has("tags"))  bookmark.tags = data.string("tags", null);
    }
}
