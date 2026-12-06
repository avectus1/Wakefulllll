package com.misanthropy.slothfullllll;

import com.google.common.base.Suppliers;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.serialization.Dynamic;
import java.util.function.Supplier;

public final class LazyDataFixer implements DataFixer {
    private final Supplier<DataFixer> real;

    public LazyDataFixer(Supplier<DataFixer> factory) {
        this.real = Suppliers.memoize(factory::get);
    }

    @Override
    public <T> Dynamic<T> update(DSL.TypeReference type, Dynamic<T> input, int version, int newVersion) {
        return version >= newVersion ? input : this.real.get().update(type, input, version, newVersion);
    }

    @Override
    public Schema getSchema(int key) {
        return this.real.get().getSchema(key);
    }
}
