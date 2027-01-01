package io.github.fabricators_of_create.porting_lib.models.generators;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.Identifier;

/**
 * Porting-Lib has no 26.3 version; local implementation.
 *
 * <p>In datagen {@link ModelFile} represents a model reference, so
 * {@link #toJSON()} returns the model id string (consumed by the blockstate's
 * {@code model} field and {@link ModelBuilder}'s {@code parent} field).
 * The full model JSON is produced by {@link ModelBuilder#toJSON()}.</p>
 */
public abstract class ModelFile {
    protected Identifier location;
    protected boolean validation;

    public ModelFile(final Identifier location) {
        this.location = location;
        this.validation = true;
    }

    public Identifier getLocation() {
        return this.location;
    }

    public boolean hasValidation() {
        return this.validation;
    }

    public ModelFile setValidation(final boolean validation) {
        this.validation = validation;
        return this;
    }

    public com.google.gson.JsonElement toJSON() {
        return new JsonPrimitive(this.location.toString());
    }

    @Override
    public String toString() {
        return String.valueOf(this.location);
    }

    public static class ExistingModelFile extends ModelFile {
        public ExistingModelFile(final Identifier location) {
            super(location);
        }
    }

    public static class UncheckedModelFile extends ModelFile {
        public UncheckedModelFile(final Identifier location) {
            super(location);
            this.validation = false;
        }

        public UncheckedModelFile(final String path) {
            this(Identifier.withDefaultNamespace(path));
        }
    }
}
