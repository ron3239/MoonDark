package com.moonDark.structure;

/** Конструктор структур (правки 4): свой Structure Block — до 512 блоков на сторону, без подвисаний и с отменой. */
public class StructureConstructorBlock extends ToolBlock {

    public StructureConstructorBlock(Properties properties) {
        super(properties, StructureConstructorBlockEntity::new);
    }
}
