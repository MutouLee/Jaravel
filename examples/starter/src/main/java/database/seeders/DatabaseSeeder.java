package database.seeders;

import app.models.Todo;
import net.dobeen.jaravel.migration.Seeder;

/**
 * 演示数据。只有在表为空时才插入 —— 第二次启动不会重复。
 */
public class DatabaseSeeder implements Seeder {

    @Override
    public void run() {
        if (Todo.query().count() > 0) return;

        todo("阅读 Jaravel 快速开始");
        todo("把示例跑起来");
        todo("写第一个迁移");
    }

    private void todo(String title) {
        Todo todo = new Todo();
        todo.title = title;
        todo.save();
    }
}
