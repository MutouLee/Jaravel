package net.dobeen.jaravel.migration.fixtures.m_2026_10_29_130000;

import net.dobeen.jaravel.migration.Migration;
import net.dobeen.jaravel.migration.schema.Schema;

/** 故意失败:引用不存在的表 */
public class Failing implements Migration {

    @Override
    public void up() {
        Schema.table("no_such_table", t -> t.string("x"));
    }
}
