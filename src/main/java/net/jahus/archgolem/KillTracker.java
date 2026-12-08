package net.jahus.archgolem;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player villager kill counts.
 * Primary store: Fabric persistent attachment on the player entity.
 * Secondary in-memory index (uuid to name + kills)
 * for offline suggestions / admin commands
 * without calling Mojang services.
 */
public final class KillTracker {
	public record Entry(String name, int kills) {
		public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("name").forGetter(Entry::name),
				Codec.INT.fieldOf("kills").forGetter(Entry::kills)
		).apply(i, Entry::new));
	}

	public static AttachmentType<Entry> ATTACHMENT;

	private static final Map<UUID, Entry> CACHE = new ConcurrentHashMap<>();

	private KillTracker() {
	}

	public static void init() {
		ATTACHMENT = AttachmentRegistry.create(
				Identifier.fromNamespaceAndPath(ArchGolemMod.MOD_ID, "villager_kills"),
				builder -> builder
						.persistent(Entry.CODEC)
						.initializer(() -> new Entry("", 0))
		);
	}

	public static int addKill(ServerPlayer player) {
		Entry current = getEntry(player);
		Entry next = new Entry(playerName(player), current.kills() + 1);
		player.setAttached(ATTACHMENT, next);
		CACHE.put(player.getUUID(), next);
		return next.kills();
	}

	public static void reset(ServerPlayer player) {
		setKills(player, 0);
	}

	public static void setKills(ServerPlayer player, int kills) {
		int value = Math.max(0, kills);
		Entry next = new Entry(playerName(player), value);
		player.setAttached(ATTACHMENT, next);
		CACHE.put(player.getUUID(), next);
	}

	public static int get(ServerPlayer player) {
		return getEntry(player).kills();
	}

	public static Entry getEntry(ServerPlayer player) {
		Entry attached = player.getAttached(ATTACHMENT);
		if (attached == null) {
			return CACHE.getOrDefault(player.getUUID(), new Entry(playerName(player), 0));
		}
		Entry named = attached.name().isEmpty()
				? new Entry(playerName(player), attached.kills())
				: attached;
		CACHE.put(player.getUUID(), named);
		return named;
	}

	/** Online players + cached names. No Mojang lookups. */
	public static List<String> suggestPlayerNames(MinecraftServer server) {
		List<String> names = new ArrayList<>();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			names.add(playerName(p));
		}
		for (Entry e : CACHE.values()) {
			if (!e.name().isEmpty() && names.stream().noneMatch(n -> n.equalsIgnoreCase(e.name()))) {
				names.add(e.name());
			}
		}
		names.sort(String.CASE_INSENSITIVE_ORDER);
		return names;
	}

	/** Only names with kills > 0. */
	public static List<String> suggestPlayersWithKills(MinecraftServer server) {
		List<String> names = new ArrayList<>();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (get(p) > 0) {
				names.add(playerName(p));
			}
		}
		for (Entry e : CACHE.values()) {
			if (e.kills() > 0 && !e.name().isEmpty()
					&& names.stream().noneMatch(n -> n.equalsIgnoreCase(e.name()))) {
				names.add(e.name());
			}
		}
		names.sort(String.CASE_INSENSITIVE_ORDER);
		return names;
	}

	public static Optional<ServerPlayer> findOnline(MinecraftServer server, String name) {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (playerName(p).equalsIgnoreCase(name)) {
				return Optional.of(p);
			}
		}
		return Optional.empty();
	}

	public static Optional<Entry> findCached(String name) {
		for (Entry e : CACHE.values()) {
			if (e.name().equalsIgnoreCase(name)) {
				return Optional.of(e);
			}
		}
		return Optional.empty();
	}

	public static void zeroCachedByName(String name) {
		for (var it = CACHE.entrySet().iterator(); it.hasNext(); ) {
			var e = it.next();
			if (e.getValue().name().equalsIgnoreCase(name)) {
				CACHE.put(e.getKey(), new Entry(e.getValue().name(), 0));
				return;
			}
		}
	}

	public static void setCachedByName(String name, int kills) {
		int value = Math.max(0, kills);
		for (var e : CACHE.entrySet()) {
			if (e.getValue().name().equalsIgnoreCase(name)) {
				CACHE.put(e.getKey(), new Entry(e.getValue().name(), value));
				return;
			}
		}
		// Unknown offline name: store under a name-only synthetic key is impossible without UUID.
		// Keep a side map by name for display until they join.
		NAME_ONLY.put(name, value);
	}

	private static final Map<String, Integer> NAME_ONLY = new ConcurrentHashMap<>();

	public static void onLogin(ServerPlayer player) {
		String name = playerName(player);
		Integer pending = NAME_ONLY.remove(name);
		if (pending == null) {
			// non-case-sensitive search
			for (var e : NAME_ONLY.entrySet()) {
				if (e.getKey().equalsIgnoreCase(name)) {
					pending = NAME_ONLY.remove(e.getKey());
					break;
				}
			}
		}
		Entry attached = player.getAttached(ATTACHMENT);
		int kills = attached == null ? 0 : attached.kills();
		if (pending != null) {
			kills = pending;
		}
		Entry next = new Entry(name, kills);
		player.setAttached(ATTACHMENT, next);
		CACHE.put(player.getUUID(), next);
	}

	private static String playerName(ServerPlayer player) {
		return player.getScoreboardName();
	}
}
