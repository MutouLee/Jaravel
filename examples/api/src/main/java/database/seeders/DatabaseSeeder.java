package database.seeders;

import app.models.Bookmark;
import app.models.Bookmark_;
import app.models.User;
import app.models.User_;
import net.dobeen.jaravel.auth.hash.Hash;
import net.dobeen.jaravel.migration.Seeder;

/**
 * 演示数据。按唯一键查后创建 —— 第二次启动不会撞唯一索引。
 *
 * <p>密码是 {@code password123};用 {@code POST /api/auth/token} 换 token。
 */
public class DatabaseSeeder implements Seeder {

    public static final String DEMO_EMAIL = "demo@example.com";
    public static final String DEMO_PASSWORD = "password123";

    @Override
    public void run() {
        User demo = User.query().where(User_.email, DEMO_EMAIL).first().orElse(null);
        if (demo == null) {
            demo = new User();
            demo.name = "Demo";
            demo.email = DEMO_EMAIL;
            demo.password = Hash.make(DEMO_PASSWORD);
            demo.save();
        }

        if (Bookmark.query().where(Bookmark_.userId, demo.id).count() > 0) return;

        bookmark(demo, "https://laravel.com", "Laravel", "PHP 生态的默认选择");
        bookmark(demo, "https://spring.io", "Spring", "Java 生态的事实标准");
        bookmark(demo, "https://graalvm.org", "GraalVM", "native image 与多语言运行时");
    }

    private void bookmark(User user, String url, String title, String notes) {
        Bookmark bookmark = new Bookmark();
        bookmark.userId = user.id;
        bookmark.url = url;
        bookmark.title = title;
        bookmark.notes = notes;
        bookmark.tags = "reading,reference";
        bookmark.save();
    }
}
