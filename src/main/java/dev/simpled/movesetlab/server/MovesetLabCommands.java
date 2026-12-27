package dev.simpled.movesetlab.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.simpled.movesetlab.data.MovesetDraft;
import dev.simpled.movesetlab.data.MovesetExtractor;
import dev.simpled.movesetlab.data.MovesetStorage;
import dev.simpled.movesetlab.network.MovesetLabNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

import java.util.List;

public final class MovesetLabCommands {
    private MovesetLabCommands() {}

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_DRAFTS =
        (ctx, builder) -> SharedSuggestionProvider.suggest(MovesetStorage.listDrafts(), builder);

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_ACTIVE_ITEMS =
        (ctx, builder) -> SharedSuggestionProvider.suggest(
            LiveMovesetManager.active().keySet().stream().map(LiveMovesetManager::key), builder);

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_PRESETS =
        (ctx, builder) -> SharedSuggestionProvider.suggest(
            yesman.epicfight.world.capabilities.item.WeaponTypeReloadListener.entries().stream()
                .map(e -> e.getKey().toString())
                .filter(id -> !id.startsWith("movesetlab:live/")), builder);

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("movesetlab")
            .requires(src -> src.hasPermission(2))
            .then(Commands.literal("list")
                .executes(ctx -> {
                    var active = LiveMovesetManager.active();
                    if (active.isEmpty()) {
                        ctx.getSource().sendSuccess(() -> Component.translatable("movesetlab.cmd.list_empty").withStyle(ChatFormatting.GRAY), false);
                        return 0;
                    }
                    ctx.getSource().sendSuccess(() -> Component.translatable("movesetlab.cmd.list_header", active.size()).withStyle(ChatFormatting.GOLD), false);
                    active.keySet().forEach(item ->
                        ctx.getSource().sendSuccess(() -> Component.literal(" - " + LiveMovesetManager.key(item)).withStyle(ChatFormatting.AQUA), false)
                    );
                    return active.size();
                }))
            .then(Commands.literal("drafts")
                .executes(ctx -> {
                    List<String> drafts = MovesetStorage.listDrafts();
                    if (drafts.isEmpty()) {
                        ctx.getSource().sendSuccess(() -> Component.translatable("movesetlab.cmd.drafts_empty", MovesetStorage.draftsDir().toString()).withStyle(ChatFormatting.GRAY), false);
                        return 0;
                    }
                    ctx.getSource().sendSuccess(() -> Component.translatable("movesetlab.cmd.drafts_header", drafts.size()).withStyle(ChatFormatting.GOLD), false);
                    drafts.forEach(d ->
                        ctx.getSource().sendSuccess(() -> Component.literal(" - " + d).withStyle(ChatFormatting.GREEN), false)
                    );
                    return drafts.size();
                }))
            .then(Commands.literal("apply")
                .then(Commands.argument("draft", StringArgumentType.word())
                    .suggests(SUGGEST_DRAFTS)
                    .executes(ctx -> applyDraft(ctx.getSource(), StringArgumentType.getString(ctx, "draft"), false))
                    .then(Commands.literal("hand")
                        .executes(ctx -> applyDraft(ctx.getSource(), StringArgumentType.getString(ctx, "draft"), true)))))
            .then(Commands.literal("preset")
                .then(Commands.argument("preset_id", StringArgumentType.greedyString())
                    .suggests(SUGGEST_PRESETS)
                    .executes(ctx -> applyPresetToHand(ctx.getSource(), StringArgumentType.getString(ctx, "preset_id").trim()))))
            .then(Commands.literal("export")
                .then(Commands.argument("draft", StringArgumentType.word())
                    .suggests(SUGGEST_DRAFTS)
                    .executes(ctx -> exportDraft(ctx.getSource(), StringArgumentType.getString(ctx, "draft")))))
            .then(Commands.literal("reset")
                .then(Commands.literal("all")
                    .executes(ctx -> {
                        int n = LiveMovesetManager.resetAll(ctx.getSource().getServer());
                        ctx.getSource().sendSuccess(() -> Component.translatable("movesetlab.msg.reset_all", n).withStyle(ChatFormatting.YELLOW), false);
                        return n;
                    }))
                .then(Commands.literal("hand")
                    .executes(ctx -> {
                        var player = ctx.getSource().getPlayerOrException();
                        if (player.getMainHandItem().isEmpty()) {
                            ctx.getSource().sendFailure(Component.literal("No llevas ningún arma en la mano principal."));
                            return 0;
                        }
                        Item item = player.getMainHandItem().getItem();
                        boolean ok = LiveMovesetManager.reset(ctx.getSource().getServer(), item);
                        String id = LiveMovesetManager.key(item);
                        ctx.getSource().sendSuccess(() -> Component.translatable(ok ? "movesetlab.msg.reset" : "movesetlab.cmd.not_active", id).withStyle(ChatFormatting.YELLOW), false);
                        return ok ? 1 : 0;
                    }))
                .then(Commands.argument("item", StringArgumentType.greedyString())
                    .suggests(SUGGEST_ACTIVE_ITEMS)
                    .executes(ctx -> {
                        String id = StringArgumentType.getString(ctx, "item").trim();
                        Item item = MovesetLabNetwork.resolveItem(id);
                        if (item == null) {
                            ctx.getSource().sendFailure(Component.translatable("movesetlab.msg.unknown_item", id));
                            return 0;
                        }
                        boolean ok = LiveMovesetManager.reset(ctx.getSource().getServer(), item);
                        ctx.getSource().sendSuccess(() -> Component.translatable(ok ? "movesetlab.msg.reset" : "movesetlab.cmd.not_active", id).withStyle(ChatFormatting.YELLOW), false);
                        return ok ? 1 : 0;
                    })))
        );
    }

    private static int applyDraft(CommandSourceStack src, String name, boolean toHand) {
        try {
            MovesetDraft draft = MovesetStorage.loadDraft(name);
            Item item;
            String itemId;
            if (toHand) {
                var player = src.getPlayerOrException();
                if (player.getMainHandItem().isEmpty()) {
                    src.sendFailure(Component.literal("No llevas ningún arma en la mano principal."));
                    return 0;
                }
                item = player.getMainHandItem().getItem();
                itemId = LiveMovesetManager.key(item);
            } else {
                itemId = draft.item;
                item = MovesetLabNetwork.resolveItem(itemId);
                if (item == null) {
                    src.sendFailure(Component.translatable("movesetlab.msg.unknown_item", itemId));
                    return 0;
                }
            }
            CompoundTag wt = MovesetExtractor.weaponTypeTag(draft);
            CompoundTag ic = MovesetExtractor.itemCapabilityTag(draft);
            LiveMovesetManager.apply(src.getServer(), item, wt, ic);
            src.sendSuccess(() -> Component.translatable("movesetlab.msg.applied", itemId).withStyle(ChatFormatting.GREEN), false);
            return 1;
        } catch (Exception e) {
            src.sendFailure(Component.translatable("movesetlab.msg.apply_error", String.valueOf(e.getMessage())));
            return 0;
        }
    }

    private static int applyPresetToHand(CommandSourceStack src, String presetId) {
        try {
            var player = src.getPlayerOrException();
            if (player.getMainHandItem().isEmpty()) {
                src.sendFailure(Component.literal("Sostén un arma en la mano principal."));
                return 0;
            }
            Item item = player.getMainHandItem().getItem();
            CompoundTag emptyWt = new CompoundTag();
            CompoundTag ic = new CompoundTag();
            ic.putString("type", presetId);
            LiveMovesetManager.apply(src.getServer(), item, emptyWt, ic);
            String itemId = LiveMovesetManager.key(item);
            src.sendSuccess(() -> Component.literal("[MovesetLab] Aplicado preset " + presetId + " a " + itemId).withStyle(ChatFormatting.GREEN), false);
            return 1;
        } catch (Exception e) {
            src.sendFailure(Component.translatable("movesetlab.msg.apply_error", String.valueOf(e.getMessage())));
            return 0;
        }
    }

    private static int exportDraft(CommandSourceStack src, String name) {
        try {
            MovesetDraft draft = MovesetStorage.loadDraft(name);
            MovesetStorage.ExportResult res = MovesetStorage.exportDatapack(draft);
            src.sendSuccess(() -> Component.translatable("movesetlab.msg.exported", res.zipFile().toString()).withStyle(ChatFormatting.GREEN), false);
            return 1;
        } catch (Exception e) {
            src.sendFailure(Component.translatable("movesetlab.msg.export_error", String.valueOf(e.getMessage())));
            return 0;
        }
    }
}
