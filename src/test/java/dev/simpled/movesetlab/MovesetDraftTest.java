package dev.simpled.movesetlab;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.simpled.movesetlab.data.MovesetDraft;
import dev.simpled.movesetlab.data.MovesetExtractor;
import dev.simpled.movesetlab.data.MovesetStorage;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import yesman.epicfight.api.collider.Collider;
import yesman.epicfight.api.collider.MultiOBBCollider;
import yesman.epicfight.api.collider.OBBCollider;
import yesman.epicfight.gameasset.ColliderPreset;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

class MovesetDraftTest {

    @Test
    void roundTripAndTagParserCompatibility() throws Exception {
        MovesetDraft d = MovesetDraft.createDefault();
        d.name = "espada_fuego";
        d.item = "minecraft:netherite_sword";
        d.typeId = "mipack:espada_fuego";
        d.category = "longsword";
        d.defaultStyle = "two_hand";
        d.colliderNumber = 3;
        d.colliderSize = new double[]{0.0, 1.0, 2.0}; // enteros exactos deben seguir siendo TAG_Double
        d.colliderCenter = new double[]{0.0, 0.0, -1.0};
        d.combos.put("two_hand", List.of(
            "epicfight:biped/combat/longsword_auto1",
            "epicfight:biped/combat/longsword_auto2",
            "epicfight:biped/combat/longsword_dash",
            "epicfight:biped/combat/longsword_airslash"
        ));
        d.innateSkills.put("two_hand", "epicfight:liechtenauer");
        d.livingMotions.put("two_hand", Map.of(
            "idle", "epicfight:biped/living/hold_longsword",
            "walk", "epicfight:biped/living/walk_longsword"
        ));
        d.attributes.put("two_hand", Map.of(
            "damage_bonus", 4.5,
            "impact", 2.0,
            "max_strikes", 3.0
        ));

        String json = MovesetDraft.GSON.toJson(d.toFileJson());
        MovesetDraft loaded = MovesetDraft.fromFileJson(JsonParser.parseString(json).getAsJsonObject());

        assertEquals("espada_fuego", loaded.name);
        assertEquals("minecraft:netherite_sword", loaded.item);
        assertEquals("mipack:espada_fuego", loaded.typeId);
        assertEquals("longsword", loaded.category);
        assertEquals("two_hand", loaded.defaultStyle);
        assertEquals(4, loaded.combos.get("two_hand").size());
        assertEquals("epicfight:liechtenauer", loaded.innateSkills.get("two_hand"));
        assertEquals("epicfight:biped/living/hold_longsword", loaded.livingMotions.get("two_hand").get("idle"));
        assertEquals(4.5, loaded.attributes.get("two_hand").get("damage_bonus"));

        // Verificar que TagParser + ColliderPreset de Epic Fight aceptan el weapon_type generado
        CompoundTag wtTag = MovesetExtractor.weaponTypeTag(loaded);
        Collider col = ColliderPreset.deserializeSimpleCollider(wtTag.getCompound("collider"));
        assertInstanceOf(MultiOBBCollider.class, col);

        // Y para number = 1 debe producir OBBCollider
        loaded.colliderNumber = 1;
        loaded.colliderSize = new double[]{0.5, 0.5, 0.5};
        CompoundTag wtSingle = MovesetExtractor.weaponTypeTag(loaded);
        assertInstanceOf(OBBCollider.class, ColliderPreset.deserializeSimpleCollider(wtSingle.getCompound("collider")));

        // Verificar item_capability tag
        CompoundTag icTag = MovesetExtractor.itemCapabilityTag(loaded);
        assertEquals("mipack:espada_fuego", icTag.getString("type"));
        assertEquals(3, icTag.getCompound("attributes").getCompound("two_hand").getInt("max_strikes"));
    }

    @Test
    void weaponTypeAndItemCapabilityJsonHaveExactDatapackSchema() {
        MovesetDraft d = MovesetDraft.createDefault();
        JsonObject wt = d.toWeaponTypeJson();
        assertTrue(wt.has("category"));
        assertTrue(wt.has("collider"));
        assertTrue(wt.has("combos"));
        assertTrue(wt.has("innate_skills"));
        assertTrue(wt.has("livingmotion_modifier"));
        assertTrue(wt.has("styles"));
        assertEquals("one_hand", wt.getAsJsonObject("styles").get("default").getAsString());

        JsonObject ic = d.toItemCapabilityJson();
        assertEquals(d.typeId, ic.get("type").getAsString());
        assertTrue(ic.has("attributes"));
    }

    @Test
    void exportDatapackWritesValidFolderAndZip(@TempDir Path tempDir) throws Exception {
        MovesetDraft d = MovesetDraft.createDefault();
        d.name = "mi_katana";
        d.item = "minecraft:diamond_sword";
        d.typeId = "custompack:mi_katana";

        MovesetStorage.ExportResult res = MovesetStorage.exportDatapackTo(d, tempDir);

        assertTrue(Files.exists(res.folder().resolve("pack.mcmeta")));
        assertTrue(Files.exists(res.weaponTypeFile()));
        assertTrue(Files.exists(res.itemCapabilityFile()));
        assertTrue(Files.exists(res.zipFile()));

        assertTrue(res.weaponTypeFile().toString().endsWith("data/custompack/capabilities/weapons/types/mi_katana.json"));
        assertTrue(res.itemCapabilityFile().toString().endsWith("data/minecraft/capabilities/weapons/diamond_sword.json"));

        JsonObject mcmeta = JsonParser.parseString(Files.readString(res.folder().resolve("pack.mcmeta"))).getAsJsonObject();
        assertEquals(MovesetStorage.DATAPACK_FORMAT, mcmeta.getAsJsonObject("pack").get("pack_format").getAsInt());

        try (ZipFile zip = new ZipFile(res.zipFile().toFile())) {
            assertNotNull(zip.getEntry("pack.mcmeta"));
            assertNotNull(zip.getEntry("data/custompack/capabilities/weapons/types/mi_katana.json"));
            assertNotNull(zip.getEntry("data/minecraft/capabilities/weapons/diamond_sword.json"));
        }
    }
}
