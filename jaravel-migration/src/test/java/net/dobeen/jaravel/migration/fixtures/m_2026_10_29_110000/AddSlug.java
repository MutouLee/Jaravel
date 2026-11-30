package net.dobeen.jaravel.migration.fixtures.m_2026_10_29_110000;

import net.dobeen.jaravel.migration.Migration;
import net.dobeen.jaravel.migration.schema.Schema;

public class AddSlug implements Migration {

    @Override
    public void up() {
        Schema.table("posts", t -> t.string("slug").nullable());
    }

    @Override
    public void down() {
        Schema.table("posts", t -> t.dropColumn("slug"));
    }
}
