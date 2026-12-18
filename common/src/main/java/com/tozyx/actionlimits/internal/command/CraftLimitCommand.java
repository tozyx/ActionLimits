package com.tozyx.actionlimits.internal.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.tozyx.actionlimits.api.craft.CountUnit;
import com.tozyx.actionlimits.api.craft.CraftLimitsApi;
import com.tozyx.actionlimits.api.craft.CraftUsageSnapshot;
import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.matcher.OutputItemMatcher;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.data.CraftLimitService;
import com.tozyx.actionlimits.internal.rule.CraftLimitManager;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

public class CraftLimitCommand {
    private static final int ADMIN_PERMISSION_LEVEL = 2;

    private static final DynamicCommandExceptionType UNKNOWN_RULE =
            new DynamicCommandExceptionType(id -> Component.translatableWithFallback(
                    "commands.actionlimits.craft.error.unknown_rule",
                    "Unknown crafting rule: %s", id.toString()));
    private static final Dynamic2CommandExceptionType AMOUNT_EXCEEDS_LIMIT =
            new Dynamic2CommandExceptionType((amount, limit) -> Component.translatableWithFallback(
                    "commands.actionlimits.craft.error.amount_exceeds_limit",
                    "Amount %1$s exceeds the rule limit of %2$s", amount, limit));

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("craft")
                .then(buildRules())
                .then(buildInfo())
                .then(buildQuery())
                .then(buildSet())
                .then(buildReset());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildRules() {
        return Commands.literal("rules")
                .requires(CraftLimitCommand::hasAdminPermission)
                .executes(CraftLimitCommand::listRules);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildInfo() {
        return Commands.literal("info")
                .requires(CraftLimitCommand::hasAdminPermission)
                .then(ruleIdArgument().executes(CraftLimitCommand::showRuleInfo));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildQuery() {
        return Commands.literal("query")
                .then(ruleIdArgument()
                        .executes(CraftLimitCommand::querySelf)
                        .then(playerArgument()
                                .requires(CraftLimitCommand::hasAdminPermission)
                                .executes(CraftLimitCommand::queryPlayer)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSet() {
        return Commands.literal("set")
                .requires(CraftLimitCommand::hasAdminPermission)
                .then(playerArgument()
                        .then(ruleIdArgument()
                                .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                                        .executes(CraftLimitCommand::setUsage))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildReset() {
        return Commands.literal("reset")
                .requires(CraftLimitCommand::hasAdminPermission)
                .then(playerArgument()
                        .then(ruleIdArgument().executes(CraftLimitCommand::resetUsage)));
    }

    private static boolean hasAdminPermission(CommandSourceStack source) {
        return source.hasPermission(ADMIN_PERMISSION_LEVEL);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, EntitySelector> playerArgument() {
        return Commands.argument("player", EntityArgument.player());
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> ruleIdArgument() {
        return Commands.argument("ruleId", ResourceLocationArgument.id())
                .suggests(CraftLimitCommand::suggestRuleIds);
    }

    private static CompletableFuture<Suggestions> suggestRuleIds(
            CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        CraftLimitManager manager = ActionLimitsRuntime.getRuleManager(context.getSource().getServer());
        return SharedSuggestionProvider.suggestResource(
                manager.getRules().stream().map(CraftLimitRule::id), builder);
    }

    private static CraftLimitRule getRule(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ResourceLocation ruleId = ResourceLocationArgument.getId(context, "ruleId");
        CraftLimitManager manager = ActionLimitsRuntime.getRuleManager(context.getSource().getServer());
        return manager.findById(ruleId).orElseThrow(() -> UNKNOWN_RULE.create(ruleId));
    }

    private static int setUsage(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        MinecraftServer server = source.getServer();

        CraftLimitRule rule = getRule(context);
        ResourceLocation ruleId = rule.id();

        CraftLimitService service = ActionLimitsRuntime.getCraftLimitService(server);

        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        int amount = IntegerArgumentType.getInteger(context, "amount");

        if (amount > rule.limit()) {
            throw AMOUNT_EXCEEDS_LIMIT.create(amount, rule.limit());
        }
        //record previous player amount
        UUID playerId = target.getUUID();
        int previous = service.getUsedAmount(playerId, ruleId);
        service.setUsedAmount(playerId, ruleId, amount);

        source.sendSuccess(() -> Component.translatableWithFallback(
                "commands.actionlimits.craft.set.success",
                "Updated crafting usage for %1$s [%2$s]: %3$s -> %4$s",
                target.getGameProfile().getName(), ruleId.toString(), previous, amount), true);
        return 1;
    }

    private static int resetUsage(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        MinecraftServer server = source.getServer();

        CraftLimitService service = ActionLimitsRuntime.getCraftLimitService(server);

        CraftLimitRule rule = getRule(context);
        ResourceLocation ruleId = rule.id();

        ServerPlayer target = EntityArgument.getPlayer(context, "player");

        UUID playerId = target.getUUID();
        int previous = service.getUsedAmount(playerId, ruleId);
        service.resetUsedAmount(playerId, ruleId);

        source.sendSuccess(() -> Component.translatableWithFallback(
                "commands.actionlimits.craft.reset.success",
                "Reset crafting usage for %1$s [%2$s]: %3$s -> 0",
                target.getGameProfile().getName(), ruleId.toString(), previous), true);
        return 1;
    }

    //query player self
    private static int querySelf(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        return queryUsage(context, player);
    }

    private static int queryPlayer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        return queryUsage(context, target);
    }

    private static int queryUsage(CommandContext<CommandSourceStack> context, ServerPlayer target) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ResourceLocation ruleId = ResourceLocationArgument.getId(context, "ruleId");
        CraftUsageSnapshot usage = CraftLimitsApi.getUsage(source.getServer(), target.getUUID(), ruleId)
                .orElseThrow(() -> UNKNOWN_RULE.create(ruleId));

        source.sendSuccess(() -> Component.translatableWithFallback(
                "commands.actionlimits.craft.query.success",
                "Player: %1$s\nRule ID: %2$s\nCount Unit: %3$s\nUsed: %4$s\nLimit: %5$s\nRemaining: %6$s",
                target.getGameProfile().getName(), ruleId.toString(), formatCountUnit(usage.countUnit()),
                usage.used(), usage.limit(), usage.remaining()), false);
        return 1;
    }

    private static int showRuleInfo(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        CraftLimitRule rule = getRule(context);

        source.sendSuccess(() -> Component.translatableWithFallback(
                        "commands.actionlimits.craft.info.header",
                        "Rule ID: %s", rule.id().toString())
                .append("\n").append(describeMatcher(rule))
                .append("\n").append(Component.translatableWithFallback(
                        "commands.actionlimits.craft.info.unit",
                        "Count Unit: %s", formatCountUnit(rule.countUnit())))
                .append("\n").append(Component.translatableWithFallback(
                        "commands.actionlimits.craft.info.limit",
                        "Limit: %s", rule.limit()))
                .append("\n").append(switch (rule.automationPolicy()) {
                    case DENY -> Component.translatableWithFallback(
                            "commands.actionlimits.craft.info.deny", "Automation: Blocked");
                    case IGNORE -> Component.translatableWithFallback(
                            "commands.actionlimits.craft.info.ignore", "Automation: Rule ignored");
                }), false);
        return 1;
    }

    private static Component describeMatcher(CraftLimitRule rule) {
        return switch (rule.matcher()) {
            case RecipeMatcher recipe -> Component.translatableWithFallback(
                    "commands.actionlimits.craft.info.recipe",
                    "Matcher: Recipe\nRecipes: %s", formatIds(recipe.recipeIds()));
            case OutputItemMatcher output -> Component.translatableWithFallback(
                    "commands.actionlimits.craft.info.output",
                    "Matcher: Output Item\nItems: %s", formatIds(output.itemIds()));
            default -> Component.translatableWithFallback(
                    "commands.actionlimits.craft.info.custom",
                    "Matcher: Custom");
        };
    }

    private static Component formatCountUnit(CountUnit unit) {
        return switch (unit) {
            case CRAFTS -> Component.translatableWithFallback(
                    "actionlimits.count_unit.crafts",
                    "Crafts");
            case ITEMS -> Component.translatableWithFallback(
                    "actionlimits.count_unit.items",
                    "Items");
        };
    }

    private static String formatIds(Collection<ResourceLocation> ids) {
        return ids.stream().map(ResourceLocation::toString).sorted().collect(Collectors.joining(", "));
    }

    private static int listRules(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        MinecraftServer server = source.getServer();
        CraftLimitManager manager = ActionLimitsRuntime.getRuleManager(server);
        Collection<CraftLimitRule> rules = manager.getRules();
        source.sendSuccess(() -> Component.translatableWithFallback(
                "commands.actionlimits.craft.rules.header",
                "Registered crafting rules: %s", rules.size()), false);
        for (CraftLimitRule rule : rules) {
            source.sendSuccess(
                    () -> Component.literal("- " + rule.id()), false);
        }
        return 1;
    }
}
