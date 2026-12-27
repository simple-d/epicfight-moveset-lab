package dev.simpled.movesetlab.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Persistencia en disco dentro de {@code config/movesetlab/}:
 * <ul>
 *   <li>{@code drafts/<nombre>.json} — borradores editables también con editor externo</li>
 *   <li>{@code exports/<nombre>/} y {@code exports/<nombre>.zip} — datapack de Minecraft 1.21.1 listo para usar</li>
 * </ul>
 */
public final class MovesetStorage {
    private MovesetStorage() {}

    /** pack_format de datapacks para Minecraft 1.21.1 */
    public static final int DATAPACK_FORMAT = 48;

    public static Path rootDir() {
        return FMLPaths.CONFIGDIR.get().resolve("movesetlab");
    }

    public static Path draftsDir() {
        return rootDir().resolve("drafts");
    }

    public static Path exportsDir() {
        return rootDir().resolve("exports");
    }

    public static List<String> listDrafts() {
        Path dir = draftsDir();
        if (!Files.isDirectory(dir)) return List.of();
        List<String> out = new ArrayList<>();
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(p -> p.getFileName().toString().endsWith(".json"))
             .map(p -> {
                 String n = p.getFileName().toString();
                 return n.substring(0, n.length() - 5);
             })
             .sorted(Comparator.naturalOrder())
             .forEach(out::add);
        } catch (IOException ignored) {}
        return out;
    }

    public static Path saveDraft(MovesetDraft draft) throws IOException {
        String safe = MovesetExtractor.sanitizeName(draft.name);
        draft.name = safe;
        Files.createDirectories(draftsDir());
        Path file = draftsDir().resolve(safe + ".json");
        Files.writeString(file, MovesetDraft.GSON.toJson(draft.toFileJson()), StandardCharsets.UTF_8);
        return file;
    }

    public static MovesetDraft loadDraft(String name) throws IOException {
        String safe = MovesetExtractor.sanitizeName(name);
        Path file = draftsDir().resolve(safe + ".json");
        if (!Files.exists(file)) {
            throw new IOException("No existe el borrador: " + file.getFileName());
        }
        String raw = Files.readString(file, StandardCharsets.UTF_8);
        JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
        MovesetDraft draft = MovesetDraft.fromFileJson(obj);
        if (draft.name == null || draft.name.isBlank()) draft.name = safe;
        return draft;
    }

    public static boolean deleteDraft(String name) throws IOException {
        String safe = MovesetExtractor.sanitizeName(name);
        return Files.deleteIfExists(draftsDir().resolve(safe + ".json"));
    }

    public record ExportResult(Path folder, Path zipFile, Path weaponTypeFile, Path itemCapabilityFile) {}

    /**
     * Exporta el borrador como un datapack de Minecraft 1.21.1 completo (carpeta + archivo .zip).
     */
    public static ExportResult exportDatapack(MovesetDraft draft) throws IOException {
        return exportDatapackTo(draft, exportsDir());
    }

    public static ExportResult exportDatapackTo(MovesetDraft draft, Path baseExportsDir) throws IOException {
        String packName = MovesetExtractor.sanitizeName(draft.name);

        ResourceLocation typeRl = ResourceLocation.tryParse(draft.typeId);
        if (typeRl == null) {
            typeRl = ResourceLocation.fromNamespaceAndPath("movesetlab", packName);
        }
        ResourceLocation itemRl = ResourceLocation.tryParse(draft.item);
        if (itemRl == null) {
            throw new IOException("Item inválido para exportar: " + draft.item);
        }

        // Asegurar que el item_capability referencie el typeRl elegido
        MovesetDraft copy = draft.copy();
        copy.typeId = typeRl.toString();

        String packMcmeta = MovesetDraft.GSON.toJson(createPackMcmeta(packName, itemRl.toString()));
        String weaponTypeJson = MovesetDraft.GSON.toJson(copy.toWeaponTypeJson());
        String itemCapJson = MovesetDraft.GSON.toJson(copy.toItemCapabilityJson());

        String typeRel = "data/" + typeRl.getNamespace() + "/capabilities/weapons/types/" + typeRl.getPath() + ".json";
        String itemRel = "data/" + itemRl.getNamespace() + "/capabilities/weapons/" + itemRl.getPath() + ".json";

        // 1) Carpeta descomprimida
        Path packFolder = baseExportsDir.resolve(packName);
        Path mcmetaPath = packFolder.resolve("pack.mcmeta");
        Path typePath = packFolder.resolve(typeRel);
        Path itemPath = packFolder.resolve(itemRel);

        Files.createDirectories(typePath.getParent());
        Files.createDirectories(itemPath.getParent());
        Files.writeString(mcmetaPath, packMcmeta, StandardCharsets.UTF_8);
        Files.writeString(typePath, weaponTypeJson, StandardCharsets.UTF_8);
        Files.writeString(itemPath, itemCapJson, StandardCharsets.UTF_8);

        // 2) Archivo .zip listo para arrastrar a <mundo>/datapacks/
        Path zipPath = baseExportsDir.resolve(packName + ".zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            writeZipEntry(zos, "pack.mcmeta", packMcmeta);
            writeZipEntry(zos, typeRel, weaponTypeJson);
            writeZipEntry(zos, itemRel, itemCapJson);
        }

        return new ExportResult(packFolder, zipPath, typePath, itemPath);
    }

    private static JsonObject createPackMcmeta(String name, String item) {
        JsonObject pack = new JsonObject();
        pack.addProperty("pack_format", DATAPACK_FORMAT);
        pack.addProperty("description", "Epic Fight custom moveset '" + name + "' for " + item);
        JsonObject root = new JsonObject();
        root.add("pack", pack);
        return root;
    }

    private static void writeZipEntry(ZipOutputStream zos, String path, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(path));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }
}
