package dev.simpled.movesetlab.client.gui;

import dev.simpled.movesetlab.client.ClientEvents;
import dev.simpled.movesetlab.data.MovesetDraft;
import dev.simpled.movesetlab.data.MovesetExtractor;
import dev.simpled.movesetlab.data.MovesetStorage;
import dev.simpled.movesetlab.network.C2SApplyMoveset;
import dev.simpled.movesetlab.network.C2SResetMoveset;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Editor principal en el juego para probar y exportar movesets custom de Epic Fight.
 */
public final class MovesetEditorScreen extends Screen {
    private enum Tab {
        GENERAL("movesetlab.tab.general"),
        COMBOS("movesetlab.tab.combos"),
        SKILL_MOTIONS("movesetlab.tab.skill_motions"),
        STATS("movesetlab.tab.stats"),
        DRAFTS("movesetlab.tab.drafts");

        final String langKey;
        Tab(String langKey) { this.langKey = langKey; }
    }

    private MovesetDraft draft;
    private Tab activeTab = Tab.GENERAL;
    private String activeStyle;

    // Scroll offsets para listas dinámicas
    private int comboScroll = 0;
    private int motionScroll = 0;
    private int draftScroll = 0;

    // Feedback en barra de estado
    private String statusMessage = "";
    private int statusColor = 0xCCCCCC;

    // Referencias para leer campos de texto al cambiar de pestaña / aplicar
    private EditBox itemBox, nameBox, typeIdBox;
    private EditBox colNumBox, colSxBox, colSyBox, colSzBox, colCxBox, colCyBox, colCzBox;
    private final Map<String, EditBox> statBoxes = new LinkedHashMap<>();

    // Etiquetas estáticas que se dibujan en render()
    private record Label(int x, int y, String text, int color) {}
    private final List<Label> labels = new ArrayList<>();

    private int panelLeft, panelWidth, contentTop, contentBottom;

    public MovesetEditorScreen(MovesetDraft draft) {
        super(Component.translatable("movesetlab.gui.title"));
        this.draft = draft;
        this.activeStyle = draft.defaultStyle != null && !draft.defaultStyle.isBlank() ? draft.defaultStyle : "one_hand";
    }

    @Override
    protected void init() {
        this.labels.clear();
        this.statBoxes.clear();
        this.itemBox = this.nameBox = this.typeIdBox = null;
        this.colNumBox = this.colSxBox = this.colSyBox = this.colSzBox = this.colCxBox = this.colCyBox = this.colCzBox = null;

        this.panelWidth = Math.min(540, this.width - 16);
        this.panelLeft = (this.width - this.panelWidth) / 2;
        this.contentTop = 52;
        this.contentBottom = this.height - 46;

        // Botón rápido para abrir Quick Swap
        this.addRenderableWidget(Button.builder(Component.literal("Quick Swap (N)"), b -> {
            commitInputs();
            ClientEvents.setSessionDraft(this.draft);
            this.minecraft.setScreen(new QuickSwapScreen());
        }).bounds(this.panelLeft + this.panelWidth - 96, 5, 96, 16).build());

        // 1) Barra de pestañas
        Tab[] tabs = Tab.values();
        int gap = 3;
        int tabW = (this.panelWidth - gap * (tabs.length - 1)) / tabs.length;
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            Button btn = Button.builder(Component.translatable(t.langKey), b -> switchTab(t))
                .bounds(this.panelLeft + i * (tabW + gap), 24, tabW, 20)
                .build();
            btn.active = (t != this.activeTab);
            this.addRenderableWidget(btn);
        }

        // 2) Contenido según pestaña
        switch (this.activeTab) {
            case GENERAL -> buildGeneralTab();
            case COMBOS -> buildCombosTab();
            case SKILL_MOTIONS -> buildSkillMotionsTab();
            case STATS -> buildStatsTab();
            case DRAFTS -> buildDraftsTab();
        }

        // 3) Barra inferior fija
        int bottomY = this.height - 26;
        int btnGap = 4;
        int n = 5;
        int bw = (this.panelWidth - btnGap * (n - 1)) / n;
        int bx = this.panelLeft;

        this.addRenderableWidget(Button.builder(Component.translatable("movesetlab.btn.apply"), b -> applyLive())
            .bounds(bx, bottomY, bw, 20).build());
        bx += bw + btnGap;
        this.addRenderableWidget(Button.builder(Component.translatable("movesetlab.btn.reset"), b -> resetItem())
            .bounds(bx, bottomY, bw, 20).build());
        bx += bw + btnGap;
        this.addRenderableWidget(Button.builder(Component.translatable("movesetlab.btn.save"), b -> saveCurrentDraft())
            .bounds(bx, bottomY, bw, 20).build());
        bx += bw + btnGap;
        this.addRenderableWidget(Button.builder(Component.translatable("movesetlab.btn.export"), b -> exportCurrentDraft())
            .bounds(bx, bottomY, bw, 20).build());
        bx += bw + btnGap;
        this.addRenderableWidget(Button.builder(Component.translatable("movesetlab.btn.close"), b -> onClose())
            .bounds(bx, bottomY, bw, 20).build());
    }

    private void switchTab(Tab next) {
        commitInputs();
        this.activeTab = next;
        this.rebuildWidgets();
    }

    // =========================================================================
    // PESTANA 1: GENERAL & COLLIDER
    // =========================================================================

    private void buildGeneralTab() {
        int x = this.panelLeft;
        int w = this.panelWidth;
        int y = this.contentTop + 4;

        // Fila 1: Item
        addLabel(x, y + 5, "Item:", 0xDDDDDD);
        int fieldX = x + 62;
        int rightBtnsW = 54 + 62 + 24 + 9;
        int itemW = Math.max(110, w - 62 - rightBtnsW);
        this.itemBox = editBox(fieldX, y, itemW, this.draft.item);
        int rx = fieldX + itemW + 3;
        this.addRenderableWidget(Button.builder(Component.literal("En mano"), b -> useHeldItemId())
            .bounds(rx, y, 54, 18).build());
        rx += 57;
        this.addRenderableWidget(Button.builder(Component.literal("Importar"), b -> importFromHeldItem())
            .bounds(rx, y, 62, 18).build());
        rx += 65;
        this.addRenderableWidget(Button.builder(Component.literal("..."), b -> {
            commitInputs();
            this.minecraft.setScreen(new SearchSelectScreen(this, Component.literal("Elegir Item"), RegistryCatalog.items(), val -> {
                this.draft.item = val;
                this.rebuildWidgets();
            }));
        }).bounds(rx, y, 24, 18).build());
        y += 23;

        // Fila 2: Nombre y Type ID
        int half = (w - 8) / 2;
        addLabel(x, y + 5, "Nombre:", 0xDDDDDD);
        this.nameBox = editBox(x + 62, y, half - 62, this.draft.name);
        int x2 = x + half + 8;
        addLabel(x2, y + 5, "Type ID:", 0xDDDDDD);
        this.typeIdBox = editBox(x2 + 54, y, half - 54, this.draft.typeId);
        y += 23;

        // Fila 3: Categoría, Offhand, Estilo default
        int third = (w - 8) / 3;
        this.addRenderableWidget(Button.builder(Component.literal("Cat: " + this.draft.category), b -> {
            commitInputs();
            this.minecraft.setScreen(new SearchSelectScreen(this, Component.literal("Categoría de Arma"), RegistryCatalog.weaponCategories(), val -> {
                this.draft.category = val;
                this.rebuildWidgets();
            }));
        }).bounds(x, y, third, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("Offhand: " + (this.draft.usableInOffhand ? "Sí" : "No")), b -> {
            commitInputs();
            this.draft.usableInOffhand = !this.draft.usableInOffhand;
            this.rebuildWidgets();
        }).bounds(x + third + 4, y, third, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("Estilo: " + this.draft.defaultStyle), b -> {
            commitInputs();
            this.minecraft.setScreen(new SearchSelectScreen(this, Component.literal("Estilo por Defecto"), RegistryCatalog.styles(), val -> {
                this.draft.defaultStyle = val;
                this.activeStyle = val;
                this.rebuildWidgets();
            }));
        }).bounds(x + (third + 4) * 2, y, w - (third + 4) * 2, 18).build());
        y += 23;

        // Fila 4: Hit Sound & Swing Sound
        addPickerRow(x, y, half, "Hit Sound:", this.draft.hitSound, "Elegir Hit Sound", RegistryCatalog::sounds,
            val -> this.draft.hitSound = val);
        addPickerRow(x2, y, half, "Swing:", this.draft.swingSound, "Elegir Swing Sound", RegistryCatalog::sounds,
            val -> this.draft.swingSound = val);
        y += 22;

        // Fila 5: Hit Particle
        addPickerRow(x, y, w, "Partícula:", this.draft.hitParticle, "Elegir Partícula de Golpe", RegistryCatalog::hitParticles,
            val -> this.draft.hitParticle = val);
        y += 26;

        // Sección Collider
        addLabel(x, y, "Collider / Hitbox (number, size X/Y/Z, center X/Y/Z)", 0xFFD966);
        y += 14;

        // Fila 6: number + size
        addLabel(x, y + 5, "N°:", 0xDDDDDD);
        this.colNumBox = editBox(x + 22, y, 34, String.valueOf(this.draft.colliderNumber));

        int sxStart = x + 66;
        int numW = Math.min(72, (w - 66 - 78) / 3);
        addLabel(sxStart, y + 5, "Size X:", 0xDDDDDD);
        this.colSxBox = editBox(sxStart + 42, y, numW, fmt(this.draft.colliderSize[0]));
        addLabel(sxStart + 42 + numW + 6, y + 5, "Y:", 0xDDDDDD);
        this.colSyBox = editBox(sxStart + 42 + numW + 20, y, numW, fmt(this.draft.colliderSize[1]));
        addLabel(sxStart + 42 + (numW + 20) * 2 - 14, y + 5, "Z:", 0xDDDDDD);
        this.colSzBox = editBox(sxStart + 42 + (numW + 20) * 2, y, numW, fmt(this.draft.colliderSize[2]));
        y += 22;

        // Fila 7: center
        addLabel(sxStart, y + 5, "Ctr  X:", 0xDDDDDD);
        this.colCxBox = editBox(sxStart + 42, y, numW, fmt(this.draft.colliderCenter[0]));
        addLabel(sxStart + 42 + numW + 6, y + 5, "Y:", 0xDDDDDD);
        this.colCyBox = editBox(sxStart + 42 + numW + 20, y, numW, fmt(this.draft.colliderCenter[1]));
        addLabel(sxStart + 42 + (numW + 20) * 2 - 14, y + 5, "Z:", 0xDDDDDD);
        this.colCzBox = editBox(sxStart + 42 + (numW + 20) * 2, y, numW, fmt(this.draft.colliderCenter[2]));
        y += 24;

        // Presets de collider
        addLabel(x, y + 5, "Presets:", 0xAAAAAA);
        int px = x + 52;
        int pw = (w - 52 - 5 * 3) / 6;
        addColliderPreset(px, y, pw, "Espada", 3, 0.4, 0.4, 0.7, 0.0, 0.0, -0.35); px += pw + 3;
        addColliderPreset(px, y, pw, "Espadón", 3, 0.5, 0.8, 1.0, 0.0, 0.0, -1.0); px += pw + 3;
        addColliderPreset(px, y, pw, "Lanza", 3, 0.5, 0.5, 1.0, 0.0, 0.0, -1.0); px += pw + 3;
        addColliderPreset(px, y, pw, "Daga", 3, 0.4, 0.4, 0.5, 0.0, 0.0, -0.3); px += pw + 3;
        addColliderPreset(px, y, pw, "Hacha", 3, 0.4, 0.4, 0.6, 0.0, 0.0, -0.5); px += pw + 3;
        addColliderPreset(px, y, pw, "Puño", 1, 0.4, 0.4, 0.4, 0.0, 0.0, 0.0);
    }

    private void addColliderPreset(int x, int y, int w, String label, int num, double sx, double sy, double sz, double cx, double cy, double cz) {
        this.addRenderableWidget(Button.builder(Component.literal(label), b -> {
            commitInputs();
            this.draft.colliderNumber = num;
            this.draft.colliderSize = new double[]{sx, sy, sz};
            this.draft.colliderCenter = new double[]{cx, cy, cz};
            setStatus("Collider preset: " + label, 0x88FFAA);
            this.rebuildWidgets();
        }).bounds(x, y, w, 18).build());
    }

    private void addPickerRow(int x, int y, int w, String label, String current, String title,
                              java.util.function.Supplier<List<SearchSelectScreen.Option>> supplier,
                              java.util.function.Consumer<String> setter) {
        int lw = 62;
        addLabel(x, y + 5, label, 0xDDDDDD);
        String shown = current == null || current.isBlank() ? "(por defecto)" : shortId(current);
        int clearW = 18;
        int btnW = Math.max(40, w - lw - clearW - 3);
        this.addRenderableWidget(Button.builder(Component.literal(shown), b -> {
            commitInputs();
            this.minecraft.setScreen(new SearchSelectScreen(this, Component.literal(title), supplier.get(), val -> {
                setter.accept(val);
                this.rebuildWidgets();
            }));
        }).bounds(x + lw, y, btnW, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("x"), b -> {
            commitInputs();
            setter.accept("");
            this.rebuildWidgets();
        }).bounds(x + lw + btnW + 3, y, clearW, 18).build());
    }

    // =========================================================================
    // BARRA DE ESTILO COMPARTIDA (Combos / Skill & Posturas / Stats)
    // =========================================================================

    private int buildStyleHeader() {
        int x = this.panelLeft;
        int y = this.contentTop + 2;

        List<String> knownStyles = new ArrayList<>(collectDraftStyles());
        if (!knownStyles.contains(this.activeStyle)) knownStyles.add(0, this.activeStyle);

        addLabel(x, y + 5, "Estilo:", 0xFFD966);
        this.addRenderableWidget(Button.builder(Component.literal(this.activeStyle + " (" + knownStyles.size() + ")"), b -> {
            commitInputs();
            int idx = knownStyles.indexOf(this.activeStyle);
            this.activeStyle = knownStyles.get((idx + 1) % knownStyles.size());
            this.comboScroll = 0;
            this.motionScroll = 0;
            this.rebuildWidgets();
        }).bounds(x + 42, y, 130, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("+ Estilo"), b -> {
            commitInputs();
            this.minecraft.setScreen(new SearchSelectScreen(this, Component.literal("Añadir / Cambiar Estilo"), RegistryCatalog.styles(), val -> {
                this.activeStyle = val;
                this.draft.combos.computeIfAbsent(val, k -> new ArrayList<>());
                this.comboScroll = 0;
                this.motionScroll = 0;
                this.rebuildWidgets();
            }));
        }).bounds(x + 176, y, 68, 18).build());

        boolean isDef = this.activeStyle.equals(this.draft.defaultStyle);
        Button defBtn = Button.builder(Component.literal(isDef ? "★ Por defecto" : "Fijar default"), b -> {
            commitInputs();
            this.draft.defaultStyle = this.activeStyle;
            setStatus("Estilo por defecto: " + this.activeStyle, 0x88FFAA);
            this.rebuildWidgets();
        }).bounds(x + 248, y, 96, 18).build();
        defBtn.active = !isDef;
        this.addRenderableWidget(defBtn);

        return y + 24;
    }

    private Set<String> collectDraftStyles() {
        Set<String> s = new LinkedHashSet<>();
        if (this.draft.defaultStyle != null && !this.draft.defaultStyle.isBlank()) s.add(this.draft.defaultStyle);
        s.addAll(this.draft.combos.keySet());
        s.addAll(this.draft.innateSkills.keySet());
        s.addAll(this.draft.livingMotions.keySet());
        s.addAll(this.draft.attributes.keySet());
        if (s.isEmpty()) s.add("one_hand");
        return s;
    }

    // =========================================================================
    // PESTANA 2: COMBOS (Auto Attacks + Dash + Air Slash)
    // =========================================================================

    private void buildCombosTab() {
        int y = buildStyleHeader();
        int x = this.panelLeft;
        int w = this.panelWidth;

        addLabel(x, y, "Orden de Epic Fight: Auto #1..N, penúltimo = Dash, último = Aéreo (Air Slash)", 0xAAAAAA);
        y += 13;

        List<String> combo = this.draft.combos.computeIfAbsent(this.activeStyle, k -> new ArrayList<>());
        int rowH = 22;
        int listBottom = this.contentBottom - 26;
        int maxRows = Math.max(1, (listBottom - y) / rowH);
        int maxScroll = Math.max(0, combo.size() - maxRows);
        this.comboScroll = Math.max(0, Math.min(this.comboScroll, maxScroll));

        if (combo.isEmpty()) {
            addLabel(x + 6, y + 8, "Sin ataques en este estilo. Pulsa '+ Añadir ataque' para agregar animaciones.", 0x999999);
        } else {
            for (int row = 0; row < maxRows && (row + this.comboScroll) < combo.size(); row++) {
                int idx = row + this.comboScroll;
                int ry = y + row * rowH;
                String animId = combo.get(idx);
                String role = comboRoleLabel(idx, combo.size());
                int roleColor = role.equals("DASH") ? 0x66CCFF : (role.equals("AIR") ? 0xCC99FF : 0xFFE088);

                addLabel(x, ry + 5, role, roleColor);

                int btnRightW = 20 + 20 + 20 + 6;
                int animBtnW = Math.max(120, w - 58 - btnRightW);
                this.addRenderableWidget(Button.builder(Component.literal(animId), b -> {
                    openAnimationPicker("Cambiar " + role, true, val -> {
                        combo.set(idx, val);
                        this.rebuildWidgets();
                    });
                }).bounds(x + 56, ry, animBtnW, 18).build());

                int bx = x + 56 + animBtnW + 2;
                Button up = Button.builder(Component.literal("↑"), b -> {
                    if (idx > 0) {
                        String tmp = combo.get(idx - 1);
                        combo.set(idx - 1, combo.get(idx));
                        combo.set(idx, tmp);
                        this.rebuildWidgets();
                    }
                }).bounds(bx, ry, 20, 18).build();
                up.active = idx > 0;
                this.addRenderableWidget(up);

                Button down = Button.builder(Component.literal("↓"), b -> {
                    if (idx + 1 < combo.size()) {
                        String tmp = combo.get(idx + 1);
                        combo.set(idx + 1, combo.get(idx));
                        combo.set(idx, tmp);
                        this.rebuildWidgets();
                    }
                }).bounds(bx + 22, ry, 20, 18).build();
                down.active = idx + 1 < combo.size();
                this.addRenderableWidget(down);

                this.addRenderableWidget(Button.builder(Component.literal("×"), b -> {
                    combo.remove(idx);
                    this.rebuildWidgets();
                }).bounds(bx + 44, ry, 20, 18).build());
            }
        }

        if (maxScroll > 0) {
            addLabel(x + w - 90, listBottom + 5, "Scroll " + (this.comboScroll + 1) + "-" + Math.min(combo.size(), this.comboScroll + maxRows) + "/" + combo.size(), 0x888888);
        }

        int actY = listBottom + 2;
        this.addRenderableWidget(Button.builder(Component.literal("+ Añadir ataque"), b ->
            openAnimationPicker("Añadir Animación de Ataque", true, val -> {
                combo.add(val);
                this.rebuildWidgets();
            })
        ).bounds(x, actY, 124, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("+ Auto antes de Dash"), b ->
            openAnimationPicker("Insertar Auto Attack", true, val -> {
                int insertAt = combo.size() >= 2 ? combo.size() - 2 : combo.size();
                combo.add(insertAt, val);
                this.rebuildWidgets();
            })
        ).bounds(x + 128, actY, 134, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("Vaciar"), b -> {
            combo.clear();
            this.rebuildWidgets();
        }).bounds(x + 266, actY, 56, 18).build());
    }

    private static String comboRoleLabel(int idx, int total) {
        if (total >= 3) {
            if (idx == total - 1) return "AIR";
            if (idx == total - 2) return "DASH";
        } else if (total == 2 && idx == 1) {
            return "DASH";
        }
        return "AUTO " + (idx + 1);
    }

    // =========================================================================
    // PESTANA 3: HABILIDAD ESPECIAL (INNATE) & POSTURAS (LIVING MOTIONS)
    // =========================================================================

    private void buildSkillMotionsTab() {
        int y = buildStyleHeader();
        int x = this.panelLeft;
        int w = this.panelWidth;

        // Innate Skill
        String curSkill = this.draft.innateSkills.getOrDefault(this.activeStyle, "");
        addLabel(x, y + 5, "Innate Skill:", 0xFFD966);
        int skillW = Math.max(140, w - 76 - 52 - 4);
        this.addRenderableWidget(Button.builder(
            Component.literal(curSkill.isBlank() ? "(ninguna)" : curSkill),
            b -> this.minecraft.setScreen(new SearchSelectScreen(
                this, Component.literal("Elegir Habilidad Especial (Innate Skill)"),
                RegistryCatalog.innateSkills(), "Solo Innate", true,
                val -> {
                    this.draft.innateSkills.put(this.activeStyle, val);
                    this.rebuildWidgets();
                }
            ))
        ).bounds(x + 76, y, skillW, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("Quitar"), b -> {
            this.draft.innateSkills.remove(this.activeStyle);
            this.rebuildWidgets();
        }).bounds(x + 76 + skillW + 4, y, 52, 18).build());
        y += 24;

        // Living Motions
        addLabel(x, y, "Living Motions (idle, walk, run, chase, sneak, block, jump, swim...):", 0xAAAAAA);
        y += 13;

        Map<String, String> lms = this.draft.livingMotions.computeIfAbsent(this.activeStyle, k -> new LinkedHashMap<>());
        List<Map.Entry<String, String>> entries = new ArrayList<>(lms.entrySet());

        int rowH = 22;
        int listBottom = this.contentBottom - 26;
        int maxRows = Math.max(1, (listBottom - y) / rowH);
        int maxScroll = Math.max(0, entries.size() - maxRows);
        this.motionScroll = Math.max(0, Math.min(this.motionScroll, maxScroll));

        if (entries.isEmpty()) {
            addLabel(x + 6, y + 8, "Sin living motions en este estilo. Usa los botones de abajo para añadir.", 0x999999);
        } else {
            for (int row = 0; row < maxRows && (row + this.motionScroll) < entries.size(); row++) {
                Map.Entry<String, String> e = entries.get(row + this.motionScroll);
                int ry = y + row * rowH;
                String motion = e.getKey();
                String anim = e.getValue();

                addLabel(x, ry + 5, motion, 0x88DDFF);
                int animW = Math.max(120, w - 82 - 24);
                this.addRenderableWidget(Button.builder(Component.literal(anim), b ->
                    openAnimationPicker("Animación para " + motion, false, val -> {
                        lms.put(motion, val);
                        this.rebuildWidgets();
                    })
                ).bounds(x + 80, ry, animW, 18).build());

                this.addRenderableWidget(Button.builder(Component.literal("×"), b -> {
                    lms.remove(motion);
                    this.rebuildWidgets();
                }).bounds(x + 80 + animW + 3, ry, 20, 18).build());
            }
        }

        if (maxScroll > 0) {
            addLabel(x + w - 90, listBottom + 5, "Scroll " + (this.motionScroll + 1) + "-" + Math.min(entries.size(), this.motionScroll + maxRows) + "/" + entries.size(), 0x888888);
        }

        // Botones para añadir living motions
        int actY = listBottom + 2;
        int bx = x;
        this.addRenderableWidget(Button.builder(Component.literal("+ Motion..."), b ->
            this.minecraft.setScreen(new SearchSelectScreen(this, Component.literal("Elegir Living Motion"), RegistryCatalog.livingMotions(), motion ->
                openAnimationPicker("Animación para " + motion, false, anim -> {
                    lms.put(motion, anim);
                    this.rebuildWidgets();
                })
            ))
        ).bounds(bx, actY, 82, 18).build());
        bx += 86;

        String[] quick = {"idle", "walk", "run", "block", "sneak", "jump"};
        for (String q : quick) {
            if (bx + 46 > x + w - 92) break;
            this.addRenderableWidget(Button.builder(Component.literal("+" + q), b ->
                openAnimationPicker("Animación para " + q, false, anim -> {
                    lms.put(q, anim);
                    this.rebuildWidgets();
                })
            ).bounds(bx, actY, 46, 18).build());
            bx += 49;
        }
    }

    // =========================================================================
    // PESTANA 4: STATS (ATRIBUTOS POR ESTILO)
    // =========================================================================

    private void buildStatsTab() {
        int y = buildStyleHeader();
        int x = this.panelLeft;
        int w = this.panelWidth;

        addLabel(x, y, "Deja un campo vacío para no sobreescribir el atributo en este estilo.", 0xAAAAAA);
        y += 16;

        Map<String, Double> attrs = this.draft.attributes.getOrDefault(this.activeStyle, Map.of());
        String[][] rows = {
            {"damage_bonus",   "Daño extra (damage_bonus)",           "Suma al daño base del arma"},
            {"speed_bonus",    "Velocidad (speed_bonus)",             "Modificador de velocidad de ataque"},
            {"impact",         "Impacto / Stun (impact)",             "Fuerza de aturdimiento / guard break"},
            {"armor_negation", "Penetración (armor_negation)",        "Porcentaje de armadura ignorada (0-100)"},
            {"max_strikes",    "Objetivos máx. (max_strikes)",        "Entidades golpeadas por ataque (entero)"},
            {"reach",          "Alcance extra (reach)",               "Alcance adicional en bloques"}
        };

        for (String[] r : rows) {
            String key = r[0];
            addLabel(x, y + 5, r[1], 0xFFFFFF);
            Double val = attrs.get(key);
            String str = val == null ? "" : (key.equals("max_strikes") ? String.valueOf((int) Math.round(val)) : fmt(val));
            EditBox box = editBox(x + 195, y, 76, str);
            this.statBoxes.put(key, box);

            this.addRenderableWidget(Button.builder(Component.literal("x"), b -> {
                box.setValue("");
                commitInputs();
            }).bounds(x + 275, y, 18, 18).build());

            if (w >= 460) {
                addLabel(x + 300, y + 5, r[2], 0x888888);
            }
            y += 23;
        }
    }

    // =========================================================================
    // PESTANA 5: BORRADORES & EXPORTAR
    // =========================================================================

    private void buildDraftsTab() {
        int x = this.panelLeft;
        int w = this.panelWidth;
        int y = this.contentTop + 4;

        addLabel(x, y, "Carpeta JSON: " + MovesetStorage.draftsDir().toString(), 0xAAAAAA);
        y += 14;

        List<String> drafts = MovesetStorage.listDrafts();
        int rowH = 22;
        int listBottom = this.contentBottom - 26;
        int maxRows = Math.max(1, (listBottom - y) / rowH);
        int maxScroll = Math.max(0, drafts.size() - maxRows);
        this.draftScroll = Math.max(0, Math.min(this.draftScroll, maxScroll));

        if (drafts.isEmpty()) {
            addLabel(x + 6, y + 10, "Todavía no hay borradores guardados. Pulsa 'Guardar' abajo para crear el primero.", 0x999999);
        } else {
            for (int row = 0; row < maxRows && (row + this.draftScroll) < drafts.size(); row++) {
                String name = drafts.get(row + this.draftScroll);
                int ry = y + row * rowH;

                addLabel(x + 4, ry + 5, name + ".json", 0xFFFFFF);

                int bx = x + w - (58 + 58 + 22 + 6);
                this.addRenderableWidget(Button.builder(Component.literal("Cargar"), b -> {
                    try {
                        this.draft = MovesetStorage.loadDraft(name);
                        this.activeStyle = this.draft.defaultStyle;
                        ClientEvents.setSessionDraft(this.draft);
                        setStatus("Cargado: " + name + ".json", 0x88FFAA);
                        this.activeTab = Tab.GENERAL;
                        this.rebuildWidgets();
                    } catch (Exception e) {
                        setStatus("Error cargando: " + e.getMessage(), 0xFF6666);
                    }
                }).bounds(bx, ry, 58, 18).build());

                this.addRenderableWidget(Button.builder(Component.literal("Aplicar"), b -> {
                    try {
                        MovesetDraft loaded = MovesetStorage.loadDraft(name);
                        this.draft = loaded;
                        this.activeStyle = loaded.defaultStyle;
                        ClientEvents.setSessionDraft(loaded);
                        applyLive();
                    } catch (Exception e) {
                        setStatus("Error aplicando: " + e.getMessage(), 0xFF6666);
                    }
                }).bounds(bx + 61, ry, 58, 18).build());

                this.addRenderableWidget(Button.builder(Component.literal("×"), b -> {
                    try {
                        MovesetStorage.deleteDraft(name);
                        setStatus("Eliminado: " + name + ".json", 0xFFCC66);
                        this.rebuildWidgets();
                    } catch (Exception e) {
                        setStatus("Error eliminando: " + e.getMessage(), 0xFF6666);
                    }
                }).bounds(bx + 122, ry, 22, 18).build());
            }
        }

        int actY = listBottom + 2;
        this.addRenderableWidget(Button.builder(Component.literal("Recargar lista"), b -> this.rebuildWidgets())
            .bounds(x, actY, 100, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("Abrir carpeta"), b -> {
            try {
                Files.createDirectories(MovesetStorage.rootDir());
                Util.getPlatform().openFile(MovesetStorage.rootDir().toFile());
            } catch (Exception e) {
                setStatus("No se pudo abrir la carpeta: " + e.getMessage(), 0xFF6666);
            }
        }).bounds(x + 104, actY, 100, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("Nuevo vacío"), b -> {
            this.draft = MovesetDraft.createDefault();
            this.activeStyle = this.draft.defaultStyle;
            ClientEvents.setSessionDraft(this.draft);
            setStatus("Borrador reiniciado", 0xFFCC66);
            this.activeTab = Tab.GENERAL;
            this.rebuildWidgets();
        }).bounds(x + 208, actY, 96, 18).build());
    }

    // =========================================================================
    // ACCIONES PRINCIPALES
    // =========================================================================

    private void useHeldItemId() {
        commitInputs();
        if (this.minecraft.player == null) return;
        ItemStack stack = this.minecraft.player.getMainHandItem();
        if (stack.isEmpty()) {
            setStatus("No llevas ningún item en la mano principal.", 0xFFCC66);
            return;
        }
        this.draft.item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        setStatus("Item actualizado a " + this.draft.item, 0x88FFAA);
        this.rebuildWidgets();
    }

    private void importFromHeldItem() {
        if (this.minecraft.player == null) return;
        ItemStack stack = this.minecraft.player.getMainHandItem();
        if (stack.isEmpty()) {
            setStatus("Sostén un arma en la mano principal para importarla.", 0xFFCC66);
            return;
        }
        this.draft = MovesetExtractor.fromItemStack(stack, EpicFightCapabilities.getLocalPlayerPatch(this.minecraft.player));
        this.activeStyle = this.draft.defaultStyle;
        ClientEvents.setSessionDraft(this.draft);
        setStatus("Importado moveset actual de " + this.draft.item, 0x88FFAA);
        this.rebuildWidgets();
    }

    private void applyLive() {
        if (!commitInputs()) return;
        try {
            CompoundTag wt = MovesetExtractor.weaponTypeTag(this.draft);
            CompoundTag ic = MovesetExtractor.itemCapabilityTag(this.draft);
            PacketDistributor.sendToServer(new C2SApplyMoveset(this.draft.item.trim(), wt, ic));
            ClientEvents.setSessionDraft(this.draft);
            setStatus("Enviado al servidor para " + this.draft.item + " — ¡pruébalo ahora!", 0x88FFAA);
        } catch (Exception e) {
            setStatus("Error en moveset: " + e.getMessage(), 0xFF6666);
        }
    }

    private void resetItem() {
        commitInputs();
        PacketDistributor.sendToServer(new C2SResetMoveset(this.draft.item.trim()));
        setStatus("Solicitada restauración de " + this.draft.item, 0xFFCC66);
    }

    private void saveCurrentDraft() {
        if (!commitInputs()) return;
        try {
            var path = MovesetStorage.saveDraft(this.draft);
            ClientEvents.setSessionDraft(this.draft);
            setStatus("Guardado: " + path.getFileName(), 0x88FFAA);
            if (this.activeTab == Tab.DRAFTS) this.rebuildWidgets();
        } catch (Exception e) {
            setStatus("Error guardando: " + e.getMessage(), 0xFF6666);
        }
    }

    private void exportCurrentDraft() {
        if (!commitInputs()) return;
        try {
            MovesetStorage.saveDraft(this.draft);
            var res = MovesetStorage.exportDatapack(this.draft);
            setStatus("Datapack exportado: " + res.zipFile().getFileName() + " (en config/movesetlab/exports/)", 0x88FFAA);
        } catch (Exception e) {
            setStatus("Error exportando: " + e.getMessage(), 0xFF6666);
        }
    }

    private void openAnimationPicker(String title, boolean defaultAttackOnly, java.util.function.Consumer<String> onPick) {
        commitInputs();
        this.minecraft.setScreen(new SearchSelectScreen(
            this, Component.literal(title),
            RegistryCatalog.animations(),
            "Solo ataques", defaultAttackOnly,
            onPick
        ));
    }

    /** Vuelca los valores de los EditBox visibles al objeto {@link MovesetDraft}. */
    private boolean commitInputs() {
        if (this.itemBox != null) this.draft.item = this.itemBox.getValue().trim();
        if (this.nameBox != null) this.draft.name = MovesetExtractor.sanitizeName(this.nameBox.getValue());
        if (this.typeIdBox != null) this.draft.typeId = this.typeIdBox.getValue().trim();

        try {
            if (this.colNumBox != null) this.draft.colliderNumber = Math.max(1, Integer.parseInt(this.colNumBox.getValue().trim()));
            if (this.colSxBox != null) this.draft.colliderSize[0] = parseDouble(this.colSxBox.getValue(), this.draft.colliderSize[0]);
            if (this.colSyBox != null) this.draft.colliderSize[1] = parseDouble(this.colSyBox.getValue(), this.draft.colliderSize[1]);
            if (this.colSzBox != null) this.draft.colliderSize[2] = parseDouble(this.colSzBox.getValue(), this.draft.colliderSize[2]);
            if (this.colCxBox != null) this.draft.colliderCenter[0] = parseDouble(this.colCxBox.getValue(), this.draft.colliderCenter[0]);
            if (this.colCyBox != null) this.draft.colliderCenter[1] = parseDouble(this.colCyBox.getValue(), this.draft.colliderCenter[1]);
            if (this.colCzBox != null) this.draft.colliderCenter[2] = parseDouble(this.colCzBox.getValue(), this.draft.colliderCenter[2]);
        } catch (NumberFormatException e) {
            setStatus("Número inválido en Collider: " + e.getMessage(), 0xFF6666);
            return false;
        }

        if (!this.statBoxes.isEmpty()) {
            Map<String, Double> map = new LinkedHashMap<>();
            for (Map.Entry<String, EditBox> e : this.statBoxes.entrySet()) {
                String raw = e.getValue().getValue().trim();
                if (raw.isEmpty()) continue;
                try {
                    map.put(e.getKey(), Double.parseDouble(raw));
                } catch (NumberFormatException ex) {
                    setStatus("Valor numérico inválido en " + e.getKey() + ": " + raw, 0xFF6666);
                    return false;
                }
            }
            if (map.isEmpty()) this.draft.attributes.remove(this.activeStyle);
            else this.draft.attributes.put(this.activeStyle, map);
        }

        return true;
    }

    // =========================================================================
    // RENDER & INPUT
    // =========================================================================

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int delta = scrollY > 0 ? -1 : 1;
        if (this.activeTab == Tab.COMBOS) {
            this.comboScroll = Math.max(0, this.comboScroll + delta);
            this.rebuildWidgets();
            return true;
        } else if (this.activeTab == Tab.SKILL_MOTIONS) {
            this.motionScroll = Math.max(0, this.motionScroll + delta);
            this.rebuildWidgets();
            return true;
        } else if (this.activeTab == Tab.DRAFTS) {
            this.draftScroll = Math.max(0, this.draftScroll + delta);
            this.rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void onClose() {
        commitInputs();
        ClientEvents.setSessionDraft(this.draft);
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        // Panel semitransparente para mejorar legibilidad
        gg.fill(this.panelLeft - 6, 4, this.panelLeft + this.panelWidth + 6, this.height - 4, 0xCC111318);
        gg.renderOutline(this.panelLeft - 6, 4, this.panelWidth + 12, this.height - 8, 0xFF3A4150);

        super.render(gg, mouseX, mouseY, partialTick);

        gg.drawCenteredString(this.font, this.title, this.width / 2, 10, 0xFFFFFF);

        for (Label l : this.labels) {
            gg.drawString(this.font, l.text(), l.x(), l.y(), l.color());
        }

        if (!this.statusMessage.isEmpty()) {
            String clipped = this.font.plainSubstrByWidth(this.statusMessage, this.panelWidth);
            gg.drawCenteredString(this.font, clipped, this.width / 2, this.height - 40, this.statusColor);
        }
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    private EditBox editBox(int x, int y, int w, String value) {
        EditBox box = new EditBox(this.font, x, y, w, 18, Component.empty());
        box.setMaxLength(256);
        box.setValue(value == null ? "" : value);
        this.addRenderableWidget(box);
        return box;
    }

    private void addLabel(int x, int y, String text, int color) {
        this.labels.add(new Label(x, y, text, color));
    }

    private void setStatus(String msg, int color) {
        this.statusMessage = msg;
        this.statusColor = color;
    }

    private static double parseDouble(String raw, double def) {
        String s = raw == null ? "" : raw.trim();
        return s.isEmpty() ? def : Double.parseDouble(s);
    }

    private static String fmt(double d) {
        if (d == Math.rint(d)) return String.format(Locale.ROOT, "%.1f", d);
        return String.format(Locale.ROOT, "%.3f", d).replaceAll("0+$", "").replaceAll("\\.$", ".0");
    }

    private static String shortId(String id) {
        int colon = id.indexOf(':');
        return colon >= 0 ? id.substring(colon + 1) : id;
    }
}
