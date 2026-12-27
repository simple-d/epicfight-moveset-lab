package dev.simpled.movesetlab.data;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.LivingMotion;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.api.collider.Collider;
import yesman.epicfight.api.ex_cap.data.Moveset;
import yesman.epicfight.registry.entries.EpicFightAttributes;
import yesman.epicfight.skill.Skill;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;
import yesman.epicfight.world.capabilities.item.CapabilityItem;
import yesman.epicfight.world.capabilities.item.Style;
import yesman.epicfight.world.capabilities.item.WeaponCapability;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Extrae un {@link MovesetDraft} a partir de la capability actual de un {@link ItemStack},
 * y ofrece utilidades de conversión JSON <-> CompoundTag idénticas a las de Epic Fight.
 */
public final class MovesetExtractor {
    private MovesetExtractor() {}

    public static CompoundTag parseJsonToTag(String json) throws CommandSyntaxException {
        return TagParser.parseTag(json);
    }

    public static CompoundTag weaponTypeTag(MovesetDraft draft) throws CommandSyntaxException {
        return TagParser.parseTag(draft.toWeaponTypeJson().toString());
    }

    public static CompoundTag itemCapabilityTag(MovesetDraft draft) throws CommandSyntaxException {
        return TagParser.parseTag(draft.toItemCapabilityJson().toString());
    }

    /**
     * Construye un borrador inicial inspeccionando el arma actual en Epic Fight (tanto ExCap como legacy).
     * Si el item no tiene {@link WeaponCapability}, devuelve un borrador por defecto apuntando a ese item.
     */
    public static MovesetDraft fromItemStack(ItemStack stack, PlayerPatch<?> playerPatch) {
        MovesetDraft draft = MovesetDraft.createDefault();
        if (stack.isEmpty()) return draft;

        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        draft.item = itemId.toString();
        draft.name = sanitizeName(itemId.getPath() + "_custom");
        draft.typeId = "movesetlab:" + draft.name;

        CapabilityItem cap = EpicFightCapabilities.getItemStackCapability(stack);
        if (cap.isEmpty()) return draft;

        if (cap.getWeaponCategory() != null) {
            draft.category = cap.getWeaponCategory().toString().toLowerCase(Locale.ROOT);
        }

        // Collider
        Collider collider = cap.getWeaponCollider();
        if (collider != null) {
            try {
                CompoundTag cTag = collider.serialize(new CompoundTag());
                if (cTag.contains("number")) draft.colliderNumber = Math.max(1, cTag.getInt("number"));
                readVec3(cTag, "size", draft.colliderSize);
                readVec3(cTag, "center", draft.colliderCenter);
            } catch (Exception ignored) {
                // Algunos colliders personalizados pueden no implementar serialize().
            }
        }

        if (!(cap instanceof WeaponCapability wc)) {
            return draft;
        }

        draft.usableInOffhand = wc.canBePlacedOffhand();

        if (wc.getHitSound() != null) {
            ResourceLocation rl = BuiltInRegistries.SOUND_EVENT.getKey(wc.getHitSound());
            if (rl != null) draft.hitSound = rl.toString();
        }
        if (wc.getSmashingSound() != null) {
            ResourceLocation rl = BuiltInRegistries.SOUND_EVENT.getKey(wc.getSmashingSound());
            if (rl != null) draft.swingSound = rl.toString();
        }
        if (wc.getHitParticle() != null) {
            ResourceLocation rl = BuiltInRegistries.PARTICLE_TYPE.getKey(wc.getHitParticle());
            if (rl != null) draft.hitParticle = rl.toString();
        }

        Style activeStyle = playerPatch != null ? wc.getStyle(playerPatch) : CapabilityItem.Styles.ONE_HAND;
        if (activeStyle != null) {
            draft.defaultStyle = activeStyle.toString().toLowerCase(Locale.ROOT);
        }

        draft.combos.clear();
        draft.innateSkills.clear();
        draft.livingMotions.clear();
        draft.attributes.clear();

        // 1) Intentar extraer todos los estilos registrados vía ExCap Movesets
        for (Style style : Style.ENUM_MANAGER.universalValues()) {
            String styleName = style.toString().toLowerCase(Locale.ROOT);
            Moveset set = wc.getMovesetForStyle(style);
            // getMovesetForStyle cae al COMMON si el estilo no existe, así que evitamos duplicar COMMON en todos los estilos
            if (set != null && (style == CapabilityItem.Styles.COMMON || set != wc.getMovesetForStyle(CapabilityItem.Styles.COMMON))) {
                extractMoveset(draft, styleName, set, stack, playerPatch);
            }
            extractAttributes(draft, styleName, wc, style);
        }

        // 2) Fallback / complemento con el estilo activo del jugador (cubre WeaponCapabilities legacy y datapacks)
        if (playerPatch != null && activeStyle != null) {
            String styleName = activeStyle.toString().toLowerCase(Locale.ROOT);
            if (!draft.combos.containsKey(styleName)) {
                List<AnimationAccessor<? extends AttackAnimation>> attacks = wc.getAutoAttackMotion(playerPatch);
                if (attacks != null && !attacks.isEmpty()) {
                    List<String> ids = new ArrayList<>();
                    for (AnimationAccessor<? extends AttackAnimation> a : attacks) {
                        if (a != null && a.registryName() != null) ids.add(a.registryName().toString());
                    }
                    if (!ids.isEmpty()) draft.combos.put(styleName, ids);
                }
            }
            if (!draft.innateSkills.containsKey(styleName)) {
                Skill innate = wc.getInnateSkill(playerPatch, stack);
                if (innate != null && innate.getRegistryName() != null) {
                    draft.innateSkills.put(styleName, innate.getRegistryName().toString());
                }
            }
            if (!draft.livingMotions.containsKey(styleName)) {
                Map<LivingMotion, AnimationAccessor<? extends StaticAnimation>> lms = wc.getLivingMotionModifier(playerPatch, InteractionHand.MAIN_HAND);
                if (lms != null && !lms.isEmpty()) {
                    Map<String, String> out = new LinkedHashMap<>();
                    lms.forEach((lm, anim) -> {
                        if (lm != null && anim != null && anim.registryName() != null) {
                            out.put(lm.toString().toLowerCase(Locale.ROOT), anim.registryName().toString());
                        }
                    });
                    if (!out.isEmpty()) draft.livingMotions.put(styleName, out);
                }
            }
        }

        // Si quedó sin ningún combo (arma rara), restaurar un combo mínimo editable
        if (draft.combos.isEmpty()) {
            MovesetDraft fallback = MovesetDraft.createDefault();
            draft.combos.put(draft.defaultStyle, fallback.combos.values().iterator().next());
        }

        return draft;
    }

    private static void extractMoveset(MovesetDraft draft, String styleName, Moveset set, ItemStack stack, PlayerPatch<?> playerPatch) {
        List<AnimationAccessor<? extends AttackAnimation>> attacks = set.getComboAttackAnimations();
        if (attacks != null && !attacks.isEmpty()) {
            List<String> ids = new ArrayList<>();
            for (AnimationAccessor<? extends AttackAnimation> a : attacks) {
                if (a != null && a.registryName() != null) ids.add(a.registryName().toString());
            }
            if (!ids.isEmpty()) draft.combos.put(styleName, ids);
        }

        if (set.getWeaponInnateSkill() != null) {
            try {
                Skill s = set.getWeaponInnateSkill().apply(stack, playerPatch);
                if (s != null && s.getRegistryName() != null) {
                    draft.innateSkills.put(styleName, s.getRegistryName().toString());
                }
            } catch (Exception ignored) {}
        }

        Map<LivingMotion, AnimationAccessor<? extends StaticAnimation>> lms = set.getLivingMotionModifiers();
        if (lms != null && !lms.isEmpty()) {
            Map<String, String> out = new LinkedHashMap<>();
            lms.forEach((lm, anim) -> {
                if (lm != null && anim != null && anim.registryName() != null) {
                    out.put(lm.toString().toLowerCase(Locale.ROOT), anim.registryName().toString());
                }
            });
            if (!out.isEmpty()) draft.livingMotions.put(styleName, out);
        }
    }

    private static void extractAttributes(MovesetDraft draft, String styleName, CapabilityItem cap, Style style) {
        Map<Holder<Attribute>, AttributeModifier> map = cap.getDamageAttributesInCondition(style);
        if (map == null || map.isEmpty()) return;
        Map<String, Double> out = new LinkedHashMap<>();
        map.forEach((attr, mod) -> {
            if (attr.equals(EpicFightAttributes.ARMOR_NEGATION)) out.put("armor_negation", mod.amount());
            else if (attr.equals(EpicFightAttributes.IMPACT)) out.put("impact", mod.amount());
            else if (attr.equals(EpicFightAttributes.MAX_STRIKES)) out.put("max_strikes", mod.amount());
            else if (attr.equals(Attributes.ATTACK_DAMAGE)) out.put("damage_bonus", mod.amount());
            else if (attr.equals(Attributes.ATTACK_SPEED)) out.put("speed_bonus", mod.amount());
            else if (attr.equals(Attributes.ENTITY_INTERACTION_RANGE)) out.put("reach", mod.amount());
        });
        if (!out.isEmpty()) draft.attributes.put(styleName, out);
    }

    private static void readVec3(CompoundTag tag, String key, double[] dst) {
        if (!tag.contains(key, Tag.TAG_LIST)) return;
        ListTag list = tag.getList(key, Tag.TAG_DOUBLE);
        for (int i = 0; i < 3 && i < list.size(); i++) {
            dst[i] = list.getDouble(i);
        }
    }

    public static String sanitizeName(String raw) {
        String s = raw == null ? "" : raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\-]", "_");
        return s.isBlank() ? "nuevo_moveset" : s;
    }
}
