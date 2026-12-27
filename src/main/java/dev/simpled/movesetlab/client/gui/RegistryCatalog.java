package dev.simpled.movesetlab.client.gui;

import dev.simpled.movesetlab.client.gui.SearchSelectScreen.Option;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import yesman.epicfight.api.animation.AnimationManager;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.LivingMotion;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.api.data.reloader.SkillReloadListener;
import yesman.epicfight.particle.HitParticleType;
import yesman.epicfight.skill.SkillCategories;
import yesman.epicfight.world.capabilities.item.Style;
import yesman.epicfight.world.capabilities.item.WeaponCategory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Construye listas ordenadas para los selectores con búsqueda de la GUI.
 */
public final class RegistryCatalog {
    private RegistryCatalog() {}

    public static List<Option> animations() {
        Map<ResourceLocation, AnimationAccessor<? extends StaticAnimation>> map =
            AnimationManager.getInstance().getAnimations(a -> a != null && a.isPresent());
        List<Option> out = new ArrayList<>(map.size());
        map.forEach((rl, acc) -> {
            StaticAnimation anim = acc.get();
            boolean isAttack = anim instanceof AttackAnimation;
            String id = rl.toString();
            String label = isAttack ? "[ATK] " + id : id;
            out.add(new Option(id, label, isAttack));
        });
        out.sort(Comparator.comparing(Option::value));
        return out;
    }

    public static List<Option> innateSkills() {
        List<Option> out = new ArrayList<>();
        SkillReloadListener.getSkillNames(skill -> skill != null)
            .sorted(Comparator.comparing(ResourceLocation::toString))
            .forEach(rl -> {
                var skill = SkillReloadListener.getSkill(rl.toString());
                boolean isInnate = skill != null && skill.getCategory() == SkillCategories.WEAPON_INNATE;
                String id = rl.toString();
                out.add(new Option(id, isInnate ? "[INNATE] " + id : id, isInnate));
            });
        return out;
    }

    public static List<Option> weaponCategories() {
        return WeaponCategory.ENUM_MANAGER.universalValues().stream()
            .map(c -> c.toString().toLowerCase(Locale.ROOT))
            .sorted()
            .map(Option::new)
            .toList();
    }

    public static List<Option> styles() {
        return Style.ENUM_MANAGER.universalValues().stream()
            .map(s -> s.toString().toLowerCase(Locale.ROOT))
            .sorted()
            .map(Option::new)
            .toList();
    }

    public static List<Option> livingMotions() {
        return LivingMotion.ENUM_MANAGER.universalValues().stream()
            .map(m -> m.toString().toLowerCase(Locale.ROOT))
            .sorted()
            .map(Option::new)
            .toList();
    }

    public static List<Option> items() {
        return BuiltInRegistries.ITEM.keySet().stream()
            .map(ResourceLocation::toString)
            .sorted()
            .map(Option::new)
            .toList();
    }

    public static List<Option> sounds() {
        return BuiltInRegistries.SOUND_EVENT.keySet().stream()
            .map(ResourceLocation::toString)
            .sorted()
            .map(Option::new)
            .toList();
    }

    public static List<Option> hitParticles() {
        List<Option> out = new ArrayList<>();
        BuiltInRegistries.PARTICLE_TYPE.entrySet().forEach(e -> {
            if (e.getValue() instanceof HitParticleType) {
                out.add(new Option(e.getKey().location().toString()));
            }
        });
        out.sort(Comparator.comparing(Option::value));
        return out;
    }

    public static List<Option> weaponTypePresets() {
        List<Option> out = new ArrayList<>();
        yesman.epicfight.world.capabilities.item.WeaponTypeReloadListener.entries().forEach(e -> {
            ResourceLocation rl = e.getKey();
            // Ocultar los tipos temporales internos generados por MovesetLab
            if ("movesetlab".equals(rl.getNamespace()) && rl.getPath().startsWith("live/")) return;
            out.add(new Option(rl.toString(), "[PRESET] " + rl, false));
        });
        out.sort(Comparator.comparing(Option::value));
        return out;
    }
}
