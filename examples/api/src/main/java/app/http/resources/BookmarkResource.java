package app.http.resources;

import java.util.Map;

import app.models.Bookmark;
import net.dobeen.jaravel.api.JsonResource;
import net.dobeen.jaravel.http.Request;

public class BookmarkResource extends JsonResource<Bookmark> {

    public BookmarkResource(Bookmark bookmark) {
        super(bookmark);
    }

    @Override
    public Map<String, Object> toArray(Request request) {
        return map(request)
                .put("id", model.id)
                .put("url", model.url)
                .put("title", model.title)
                .put("notes", model.notes)
                .put("tags", model.tags)
                .put("created_at", model.createdAt)
                .build();
    }
}
