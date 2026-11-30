package apptest;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import app.models.Note;
import app.models.Note_;
import app.models.User;
import app.models.User_;
import database.seeders.DatabaseSeeder;
import net.dobeen.jaravel.permissions.Permissions;
import net.dobeen.jaravel.testing.FeatureTest;

/**
 * 演示数据必须能把 RBAC 演示跑起来:管理员有 admin 角色,
 * 第二次运行 Seeder 不重复插入。
 */
class UserSeederTest extends FeatureTest {

    @Test
    @DisplayName("Seeder 创建管理员、角色与笔记,且幂等")
    void seedsAdminAndRoleIdempotently() {
        new DatabaseSeeder().run();
        new DatabaseSeeder().run();

        User admin = User.query()
                .where(User_.email, DatabaseSeeder.ADMIN_EMAIL)
                .firstOrFail();

        assertThat(User.query().where(User_.email, DatabaseSeeder.ADMIN_EMAIL).count())
                .isEqualTo(1);
        assertThat(Permissions.hasRole(admin, "admin")).isTrue();
        assertThat(Permissions.hasPermissionTo(admin, "publish-posts")).isTrue();
        assertThat(Note.query().where(Note_.userId, admin.id).count()).isEqualTo(2);
    }
}
