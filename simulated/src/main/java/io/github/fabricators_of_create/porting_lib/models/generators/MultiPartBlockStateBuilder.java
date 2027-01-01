package io.github.fabricators_of_create.porting_lib.models.generators;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Porting-Lib has no 26.3 version; local implementation.
 */
public class MultiPartBlockStateBuilder implements IGeneratedBlockState {
    private final List<PartBuilder> parts = new ArrayList<>();

    public PartBuilder part() {
        final PartBuilder builder = new PartBuilder(this);
        this.parts.add(builder);
        return builder;
    }

    @Override
    public JsonElement toJSON() {
        final JsonArray array = new JsonArray();
        for (final PartBuilder part : this.parts) {
            // Callers commonly write ``....end().part();`` which leaves an empty part with no model
            // dangling at the end of the chain; serializing it yields the illegal "apply": [], so skip it.
            if (part.models.isEmpty()) {
                continue;
            }
            array.add(part.toJSON());
        }
        return array;
    }

    public JsonElement toJson() {
        return this.toJSON();
    }

    public static class PartBuilder {
        private final MultiPartBlockStateBuilder parent;
        private final JsonArray models = new JsonArray();
        private final Map<Property<?>, List<Comparable<?>>> conditions = new LinkedHashMap<>();

        PartBuilder(final MultiPartBlockStateBuilder parent) {
            this.parent = parent;
        }

        public ConfiguredModel.Builder<PartBuilder> modelFile(final ModelFile file) {
            return ConfiguredModel.builder(this, this::addModel).modelFile(file);
        }

        public PartBuilder addModel(final ConfiguredModel model) {
            this.models.add(model.toJSON());
            return this;
        }

        public <T extends Comparable<T>> PartBuilder condition(final Property<T> property, final T value) {
            this.conditions.computeIfAbsent(property, p -> new ArrayList<>()).add(value);
            return this;
        }

        @SafeVarargs
        public final <T extends Comparable<T>> PartBuilder condition(final Property<T> property, final T... values) {
            for (final T value : values) {
                condition(property, value);
            }
            return this;
        }

        /** In 26.3 {@link Property#getValue(String)} returns a {@link java.util.Optional}. */
        public <T extends Comparable<T>> PartBuilder condition(final Property<T> property, final String value) {
            return property.getValue(value)
                    .<PartBuilder>map(v -> condition(property, v))
                    .orElse(this);
        }

        /** In the 26.3-era porting-lib the chain ends with {@code end()}, returning to the multipart builder. */
        public MultiPartBlockStateBuilder end() {
            return this.parent;
        }

        JsonElement toJSON() {
            final JsonObject json = new JsonObject();
            json.add("apply", this.models.size() == 1 ? this.models.get(0) : this.models);
            if (!this.conditions.isEmpty()) {
                final Map<String, JsonElement> when = new TreeMap<>();
                for (final Map.Entry<Property<?>, List<Comparable<?>>> entry : this.conditions.entrySet()) {
                    final Property<?> property = entry.getKey();
                    final List<Comparable<?>> values = entry.getValue();
                    // Multiple values of one property are OR-combined in multipart, written as "a|b"
                    final StringBuilder joined = new StringBuilder();
                    for (final Comparable<?> value : values) {
                        if (joined.length() > 0) {
                            joined.append('|');
                        }
                        joined.append(render(property, value));
                    }
                    when.put(property.getName(), new JsonPrimitive(joined.toString()));
                }
                final JsonObject whenJson = new JsonObject();
                when.forEach(whenJson::add);
                json.add("when", whenJson);
            }
            return json;
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static String render(final Property property, final Comparable value) {
            return property.getName(value);
        }
    }
}
