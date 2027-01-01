package io.github.fabricators_of_create.porting_lib.conditions;

import com.google.gson.JsonObject;
import net.minecraft.util.context.ContextMap;

/** Porting-Lib has no 26.3 version; local stub. */
public interface ICondition {
    boolean test(ContextMap context);

    String getType();

    JsonObject toJson();
}
