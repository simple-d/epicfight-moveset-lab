package dev.simpled.movesetlab.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Borrador editable de un moveset. Se serializa EXACTAMENTE con el formato de datapack de Epic Fight:
 * <ul>
 *   <li>{@code weapon_type}  -> data/&lt;ns&gt;/capabilities/weapons/types/&lt;name&gt;.json</li>
 *   <li>{@code item_capability} -> data/&lt;item_ns&gt;/capabilities/weapons/&lt;item_path&gt;.json</li>
 * </ul>
 * Así, lo que se prueba en vivo es idéntico a lo que se exporta.
 */
public final class MovesetDraft {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    public static final String[] ATTRIBUTE_KEYS = {"damage_bonus", "speed_bonus", "impact", "armor_negation", "max_strikes", "reach"};

    public String name = "nuevo_moveset";
    /** Item al que se aplica, p.ej. minecraft:iron_sword */
    public String item = "minecraft:iron_sword";
    /** Id del weapon type al exportar, p.ej. mipack:mi_espada */
    public String typeId = "movesetlab:nuevo_moveset";

    // ---- weapon type ----
    public String category = "sword";
    public boolean usableInOffhand = true;
    public String hitSound = "";
    public String swingSound = "";
    public String hitParticle = "";

    public int colliderNumber = 3;
    public double[] colliderSize = {0.4, 0.4, 0.7};
    public double[] colliderCenter = {0.0, 0.0, -0.35};

    public String defaultStyle = "one_hand";
    /** Casos de estilo condicionales (se preservan tal cual del JSON). */
    public JsonArray styleCases = new JsonArray();
    /** offhand_item_compatible_predicate (se preserva tal cual). */
    public JsonArray offhandPredicates = null;
    public JsonArray customTags = null;

    public final Map<String, List<String>> combos = new LinkedHashMap<>();
    public final Map<String, String> innateSkills = new LinkedHashMap<>();
    public final Map<String, Map<String, String>> livingMotions = new LinkedHashMap<>();

    // ---- item capability ----
    /** estilo -> (atributo -> valor). Valores ausentes = no definidos. */
    public final Map<String, Map<String, Double>> attributes = new LinkedHashMap<>();

    public static MovesetDraft createDefault() {
        MovesetDraft d = new MovesetDraft();
        d.combos.put("one_hand", new ArrayList<>(List.of(
            "epicfight:biped/combat/sword_auto1",
            "epicfight:biped/combat/sword_auto2",
            "epicfight:biped/combat/sword_auto3",
            "epicfight:biped/combat/sword_dash",
            "epicfight:biped/combat/sword_airslash")));
        d.innateSkills.put("one_hand", "epicfight:sweeping_edge");
        Map<String, String> lm = new LinkedHashMap<>();
        lm.put("block", "epicfight:biped/skill/guard_sword");
        d.livingMotions.put("one_hand", lm);
        Map<String, Double> at = new LinkedHashMap<>();
        at.put("armor_negation", 0.0);
        at.put("impact", 0.5);
        at.put("max_strikes", 1.0);
        d.attributes.put("one_hand", at);
        return d;
    }

    // ------------------------------------------------------------------ export to EF json

    public JsonObject toWeaponTypeJson() {
        JsonObject o = new JsonObject();
        o.addProperty("category", this.category);
        JsonObject collider = new JsonObject();
        collider.addProperty("number", Math.max(1, this.colliderNumber));
        collider.add("size", doubles(this.colliderSize));
        collider.add("center", doubles(this.colliderCenter));
        o.add("collider", collider);
        o.addProperty("usable_in_offhand", this.usableInOffhand);
        if (!this.hitSound.isBlank()) o.addProperty("hit_sound", this.hitSound.trim());
        if (!this.swingSound.isBlank()) o.addProperty("swing_sound", this.swingSound.trim());
        if (!this.hitParticle.isBlank()) o.addProperty("hit_particle", this.hitParticle.trim());

        JsonObject combosJson = new JsonObject();
        this.combos.forEach((style, list) -> {
            if (list.isEmpty()) return;
            JsonArray arr = new JsonArray();
            list.forEach(arr::add);
            combosJson.add(style, arr);
        });
        o.add("combos", combosJson);

        JsonObject innate = new JsonObject();
        this.innateSkills.forEach((style, skill) -> {
            if (skill != null && !skill.isBlank()) innate.addProperty(style, skill);
        });
        o.add("innate_skills", innate);

        JsonObject lm = new JsonObject();
        this.livingMotions.forEach((style, map) -> {
            if (map.isEmpty()) return;
            JsonObject s = new JsonObject();
            map.forEach(s::addProperty);
            lm.add(style, s);
        });
        o.add("livingmotion_modifier", lm);

        JsonObject styles = new JsonObject();
        styles.add("cases", this.styleCases.deepCopy());
        styles.addProperty("default", this.defaultStyle);
        o.add("styles", styles);

        if (this.offhandPredicates != null) o.add("offhand_item_compatible_predicate", this.offhandPredicates.deepCopy());
        if (this.customTags != null) o.add("custom_tags", this.customTags.deepCopy());
        return o;
    }

    public JsonObject toItemCapabilityJson() {
        JsonObject o = new JsonObject();
        o.addProperty("type", this.typeId);
        JsonObject attrs = new JsonObject();
        this.attributes.forEach((style, map) -> {
            JsonObject s = new JsonObject();
            map.forEach((k, v) -> {
                if (v == null) return;
                if (k.equals("max_strikes")) s.addProperty(k, (int) Math.round(v));
                else s.addProperty(k, v);
            });
            if (s.size() > 0) attrs.add(style, s);
        });
        if (attrs.size() > 0) o.add("attributes", attrs);
        return o;
    }

    /** Archivo de borrador: contiene metadatos + ambos JSON de Epic Fight. */
    public JsonObject toFileJson() {
        JsonObject o = new JsonObject();
        o.addProperty("name", this.name);
        o.addProperty("item", this.item);
        o.addProperty("type_id", this.typeId);
        o.add("weapon_type", this.toWeaponTypeJson());
        o.add("item_capability", this.toItemCapabilityJson());
        return o;
    }

    // ------------------------------------------------------------------ import from EF json

    public static MovesetDraft fromFileJson(JsonObject o) {
        MovesetDraft d = new MovesetDraft();
        d.name = str(o, "name", d.name);
        d.item = str(o, "item", d.item);
        d.typeId = str(o, "type_id", d.typeId);
        if (o.has("weapon_type")) d.readWeaponType(o.getAsJsonObject("weapon_type"));
        if (o.has("item_capability")) d.readItemCapability(o.getAsJsonObject("item_capability"));
        return d;
    }

    public void readWeaponType(JsonObject o) {
        this.category = str(o, "category", this.category);
        this.usableInOffhand = !o.has("usable_in_offhand") || o.get("usable_in_offhand").getAsBoolean();
        this.hitSound = str(o, "hit_sound", "");
        this.swingSound = str(o, "swing_sound", "");
        this.hitParticle = str(o, "hit_particle", "");

        if (o.has("collider")) {
            JsonObject c = o.getAsJsonObject("collider");
            this.colliderNumber = c.has("number") ? c.get("number").getAsInt() : 1;
            this.colliderSize = vec(c, "size", this.colliderSize);
            this.colliderCenter = vec(c, "center", this.colliderCenter);
        }

        this.combos.clear();
        if (o.has("combos")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("combos").entrySet()) {
                List<String> list = new ArrayList<>();
                e.getValue().getAsJsonArray().forEach(el -> list.add(el.getAsString()));
                this.combos.put(e.getKey().toLowerCase(), list);
            }
        }

        this.innateSkills.clear();
        if (o.has("innate_skills")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("innate_skills").entrySet()) {
                this.innateSkills.put(e.getKey().toLowerCase(), e.getValue().getAsString());
            }
        }

        this.livingMotions.clear();
        if (o.has("livingmotion_modifier")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("livingmotion_modifier").entrySet()) {
                Map<String, String> m = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> e2 : e.getValue().getAsJsonObject().entrySet()) {
                    m.put(e2.getKey().toLowerCase(), e2.getValue().getAsString());
                }
                this.livingMotions.put(e.getKey().toLowerCase(), m);
            }
        }

        if (o.has("styles")) {
            JsonObject s = o.getAsJsonObject("styles");
            this.defaultStyle = str(s, "default", this.defaultStyle).toLowerCase();
            this.styleCases = s.has("cases") ? s.getAsJsonArray("cases").deepCopy() : new JsonArray();
        }
        this.offhandPredicates = o.has("offhand_item_compatible_predicate") ? o.getAsJsonArray("offhand_item_compatible_predicate").deepCopy() : null;
        this.customTags = o.has("custom_tags") ? o.getAsJsonArray("custom_tags").deepCopy() : null;
    }

    public void readItemCapability(JsonObject o) {
        if (o.has("type")) this.typeId = o.get("type").getAsString();
        this.attributes.clear();
        if (o.has("attributes")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("attributes").entrySet()) {
                Map<String, Double> m = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> e2 : e.getValue().getAsJsonObject().entrySet()) {
                    if (e2.getValue().isJsonPrimitive() && e2.getValue().getAsJsonPrimitive().isNumber()) {
                        m.put(e2.getKey(), e2.getValue().getAsDouble());
                    }
                }
                this.attributes.put(e.getKey().toLowerCase(), m);
            }
        }
    }

    public MovesetDraft copy() {
        return fromFileJson(this.toFileJson());
    }

    // ------------------------------------------------------------------ helpers

    private static JsonArray doubles(double[] v) {
        JsonArray a = new JsonArray();
        // Siempre como double (con decimal) para que el TagParser cree una lista de TAG_Double.
        for (double d : v) a.add(new JsonPrimitive(d == Math.rint(d) ? d + 0.0 : d));
        return a;
    }

    private static double[] vec(JsonObject o, String key, double[] def) {
        if (!o.has(key)) return def;
        JsonArray a = o.getAsJsonArray(key);
        double[] r = new double[3];
        for (int i = 0; i < 3 && i < a.size(); i++) r[i] = a.get(i).getAsDouble();
        return r;
    }

    private static String str(JsonObject o, String key, String def) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : def;
    }
}
