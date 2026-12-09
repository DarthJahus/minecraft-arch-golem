package net.jahus.archgolem;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Config file: {@code config/arch-golem.json}.
 * Attribute values accept an absolute number ({@code "200"})
 * or a multiplier of the vanilla base ({@code "x2"}, {@code "x1.5"}, {@code "*3"}).
 */
public final class ModConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("arch-golem.json");

	public static final String DEFAULT_SPAWN_MESSAGE =
			"%player% has gone too far in killing villagers. The Hosts have sent an Arch-Golem to bring %player% to justice.";

	public int killThreshold = 100;
	public double spawnChance = 0.05;
	public int searchRadius = 8;
	public int nauseaTicks = 200;
	public String golemName = "Arch-Golem";
	/** Visual / hitbox scale. Clamped to [0.25, 10]. */
	public double scale = 1.25;
	/**
	 * Broadcast when an Arch-Golem spawns.
	 * Placeholder: {@code %player%} = offender name. Empty string disables the message.
	 */
	public String spawnMessage = DEFAULT_SPAWN_MESSAGE;

	public boolean waterJump = true;
	public double waterJumpChance = 0.25;
	public boolean breakBlocks = true;
	public boolean teleport = true;
	public int teleportAfterTicks = 60;

	/** Attribute id path (e.g. max_health): absolute or xN. */
	public Map<String, String> attributes = defaultAttributes();

	public static ModConfig load() {
		ModConfig cfg = new ModConfig();
		if (!Files.isRegularFile(PATH)) {
			cfg.save();
			return cfg;
		}
		try (Reader reader = Files.newBufferedReader(PATH)) {
			JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
			if (root.has("kill_threshold")) {
				cfg.killThreshold = Math.max(1, root.get("kill_threshold").getAsInt());
			}
			if (root.has("spawn_chance")) {
				cfg.spawnChance = Math.clamp(root.get("spawn_chance").getAsDouble(), 0, 1);
			}
			if (root.has("search_radius")) {
				cfg.searchRadius = Math.max(1, root.get("search_radius").getAsInt());
			}
			if (root.has("nausea_ticks")) {
				cfg.nauseaTicks = Math.max(0, root.get("nausea_ticks").getAsInt());
			}
			if (root.has("golem_name")) {
				cfg.golemName = root.get("golem_name").getAsString();
			}
			if (root.has("scale")) {
				cfg.scale = clampScale(root.get("scale").getAsDouble());
			}
			if (root.has("spawn_message")) {
				cfg.spawnMessage = root.get("spawn_message").getAsString();
			}
			if (root.has("water_jump")) {
				cfg.waterJump = root.get("water_jump").getAsBoolean();
			}
			if (root.has("water_jump_chance")) {
				cfg.waterJumpChance = Math.clamp(root.get("water_jump_chance").getAsDouble(), 0, 1);
			}
			if (root.has("break_blocks")) {
				cfg.breakBlocks = root.get("break_blocks").getAsBoolean();
			}
			if (root.has("teleport")) {
				cfg.teleport = root.get("teleport").getAsBoolean();
			}
			if (root.has("teleport_after_ticks")) {
				cfg.teleportAfterTicks = Math.max(10, root.get("teleport_after_ticks").getAsInt());
			}
			if (root.has("attributes") && root.get("attributes").isJsonObject()) {
				cfg.attributes = new LinkedHashMap<>();
				JsonObject attrs = root.getAsJsonObject("attributes");
				for (var e : attrs.entrySet()) {
					cfg.attributes.put(e.getKey(), e.getValue().getAsString());
				}
			}
		} catch (Exception e) {
			ArchGolemMod.LOGGER.warn("Failed to read {}, using defaults: {}", PATH, e.toString());
		}
		// Rewrite so new keys appear after updates
		cfg.save();
		return cfg;
	}

	public void save() {
		JsonObject root = new JsonObject();
		root.addProperty("kill_threshold", killThreshold);
		root.addProperty("spawn_chance", spawnChance);
		root.addProperty("search_radius", searchRadius);
		root.addProperty("nausea_ticks", nauseaTicks);
		root.addProperty("golem_name", golemName);
		root.addProperty("scale", scale);
		root.addProperty("spawn_message", spawnMessage);
		root.addProperty("water_jump", waterJump);
		root.addProperty("water_jump_chance", waterJumpChance);
		root.addProperty("break_blocks", breakBlocks);
		root.addProperty("teleport", teleport);
		root.addProperty("teleport_after_ticks", teleportAfterTicks);
		JsonObject attrs = new JsonObject();
		for (var e : attributes.entrySet()) {
			attrs.addProperty(e.getKey(), e.getValue());
		}
		root.add("attributes", attrs);
		try {
			Files.createDirectories(PATH.getParent());
			try (Writer w = Files.newBufferedWriter(PATH)) {
				GSON.toJson(root, w);
			}
		} catch (IOException e) {
			ArchGolemMod.LOGGER.warn("Failed to write {}: {}", PATH, e.toString());
		}
	}

	/** Pretty dump for {@code /archgolem config get}. */
	public String formatForDisplay() {
		StringBuilder sb = new StringBuilder();
		sb.append("Arch Golem config:\n");
		sb.append("  kill_threshold = ").append(killThreshold).append('\n');
		sb.append("  spawn_chance = ").append(spawnChance).append('\n');
		sb.append("  search_radius = ").append(searchRadius).append('\n');
		sb.append("  nausea_ticks = ").append(nauseaTicks).append('\n');
		sb.append("  golem_name = ").append(golemName).append('\n');
		sb.append("  scale = ").append(scale).append('\n');
		sb.append("  spawn_message = ").append(spawnMessage).append('\n');
		sb.append("  water_jump = ").append(waterJump).append('\n');
		sb.append("  water_jump_chance = ").append(waterJumpChance).append('\n');
		sb.append("  break_blocks = ").append(breakBlocks).append('\n');
		sb.append("  teleport = ").append(teleport).append('\n');
		sb.append("  teleport_after_ticks = ").append(teleportAfterTicks).append('\n');
		sb.append("  attributes:");
		for (var e : attributes.entrySet()) {
			sb.append("\n    ").append(e.getKey()).append(" = ").append(e.getValue());
		}
		return sb.toString();
	}

	/**
	 * Defaults oriented around Hard iron-golem baseline
	 * (100 hp, ~15 attack damage attr, 0.25 speed, 100% KB resist).
	 */
	private static Map<String, String> defaultAttributes() {
		Map<String, String> m = new LinkedHashMap<>();
		m.put("max_health", "x2.5");             // 250; almost a Warden.
		m.put("attack_damage", "x2");            // stronger hits
		m.put("movement_speed", "x1.15");
		m.put("knockback_resistance", "1.0");    // already full; keep explicit
		m.put("armor", "12");                    // extra resistance
		m.put("step_height", "3.0");
		m.put("scale", "1.25");                  // bigger
		m.put("entity_interaction_range", "+2"); // absolute offset handled in resolver
		m.put("attack_range", "+2");
		m.put("jump_strength", "0.5");
		return m;
	}

	/**
	 * Parses {@code "200"}, {@code "x2.5"}, {@code "*3"}, {@code "+2"} (offset from vanilla).
	 */
	public static double resolveAttribute(String spec, double vanilla) {
		if (spec == null || spec.isBlank()) {
			return vanilla;
		}
		String s = spec.trim();
		try {
			if (s.startsWith("x") || s.startsWith("X") || s.startsWith("*")) {
				return vanilla * Double.parseDouble(s.substring(1).trim());
			}
			if (s.startsWith("+")) {
				return vanilla + Double.parseDouble(s.substring(1).trim());
			}
			if (s.startsWith("-") && s.length() > 1 && !Character.isDigit(s.charAt(0))) {
				// plain negative number falls through
			}
			return Double.parseDouble(s);
		} catch (NumberFormatException e) {
			ArchGolemMod.LOGGER.warn("Invalid attribute value '{}', using vanilla {}", spec, vanilla);
			return vanilla;
		}
	}

	public static double clampScale(double v) {
		return Math.clamp(v, 0.25, 10.0);
	}

}
