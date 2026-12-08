package net.jahus.archgolem;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

import java.util.List;


public final class ArchGolemCommands {
	private ArchGolemCommands() {
	}

	private static final SuggestionProvider<CommandSourceStack> ALL_KNOWN_PLAYERS =
			(ctx, builder) -> SharedSuggestionProvider.suggest(
					KillTracker.suggestPlayerNames(ctx.getSource().getServer()), builder);

	private static final SuggestionProvider<CommandSourceStack> PLAYERS_WITH_KILLS =
			(ctx, builder) -> SharedSuggestionProvider.suggest(
					KillTracker.suggestPlayersWithKills(ctx.getSource().getServer()), builder);

	public static void register(
			CommandDispatcher<CommandSourceStack> dispatcher,
			CommandBuildContext registryAccess,
			Commands.CommandSelection environment
	) {
		dispatcher.register(
				Commands.literal("archgolem")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.literal("get")
								.then(Commands.argument("player", StringArgumentType.word())
										.suggests(ALL_KNOWN_PLAYERS)
										.executes(ArchGolemCommands::get)))
						.then(Commands.literal("reset")
								.then(Commands.argument("player", StringArgumentType.word())
										.suggests(PLAYERS_WITH_KILLS)
										.executes(ArchGolemCommands::reset)))
						.then(Commands.literal("set")
								.then(Commands.argument("player", StringArgumentType.word())
										.suggests(ALL_KNOWN_PLAYERS)
										.then(Commands.argument("kills", IntegerArgumentType.integer(0))
												.executes(ArchGolemCommands::set))))
						.then(Commands.literal("config")
								.then(Commands.literal("get")
										.executes(ArchGolemCommands::configGet)))
		);
	}

	private static String plural(int n) {
		return n == 1 ? "" : "s";
	}

	private static int get(CommandContext<CommandSourceStack> ctx) {
		String name = StringArgumentType.getString(ctx, "player");
		var online = KillTracker.findOnline(ctx.getSource().getServer(), name);
		if (online.isPresent()) {
			int kills = KillTracker.get(online.get());
			ctx.getSource().sendSuccess(() -> Component.literal("%s has %d villager kill%s".formatted(name, kills, plural(kills))), false);
			return kills;
		}
		var cached = KillTracker.findCached(name);
		if (cached.isPresent()) {
			int kills = cached.get().kills();
			ctx.getSource().sendSuccess(() -> Component.literal("%s has %d villager kill%s (cached)".formatted(name, kills, plural(kills))), false);
			return kills;
		}
		ctx.getSource().sendFailure(Component.literal("Unknown player: " + name));
		return 0;
	}

	private static int reset(CommandContext<CommandSourceStack> ctx) {
		String name = StringArgumentType.getString(ctx, "player");
		var online = KillTracker.findOnline(ctx.getSource().getServer(), name);
		if (online.isPresent()) {
			KillTracker.reset(online.get());
			ctx.getSource().sendSuccess(() -> Component.literal("Reset villager kills for " + name), true);
			return 1;
		}
		// Offline: zero the cache entry if present
		var cached = KillTracker.findCached(name);
		if (cached.isPresent() && cached.get().kills() > 0) {
			// Find UUID in cache by rewriting. KillTracker exposes no UUID API; set via online-only attachment.
			// Best-effort: mark cache at 0 by re-adding through a package-visible path
			KillTracker.zeroCachedByName(name);
			ctx.getSource().sendSuccess(() -> Component.literal("Reset cached villager kills for " + name + " (offline)"), true);
			return 1;
		}
		ctx.getSource().sendFailure(Component.literal("No kills recorded for: " + name));
		return 0;
	}

	private static int set(CommandContext<CommandSourceStack> ctx) {
		String name = StringArgumentType.getString(ctx, "player");
		int kills = IntegerArgumentType.getInteger(ctx, "kills");
		var online = KillTracker.findOnline(ctx.getSource().getServer(), name);
		if (online.isPresent()) {
			KillTracker.setKills(online.get(), kills);
			ctx.getSource().sendSuccess(() -> Component.literal("Set %s villager kills to %d".formatted(name, kills)), true);
			return kills;
		}
		KillTracker.setCachedByName(name, kills);
		ctx.getSource().sendSuccess(() -> Component.literal("Set cached villager kills for %s to %d (offline)".formatted(name, kills)), true);
		return kills;
	}

	private static int configGet(CommandContext<CommandSourceStack> ctx) {
		String dump = ArchGolemMod.CONFIG.formatForDisplay();
		for (String line : dump.split("\n")) {
			String s = line;
			ctx.getSource().sendSuccess(() -> Component.literal(s), false);
		}
		return 1;
	}
}
