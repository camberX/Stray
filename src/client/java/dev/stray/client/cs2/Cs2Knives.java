package dev.stray.client.cs2;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.stray.Stray;
import dev.stray.client.StrayClient;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.cs2.anim.NmClip;
import dev.stray.client.cs2.anim.NmSkeleton;
import dev.stray.client.cs2.anim.Pose;
import dev.stray.client.cs2.pack.Cs2Pack;
import dev.stray.client.cs2.render.KnifeGpu;
import dev.stray.client.cs2.s2.Resource;
import dev.stray.client.cs2.s2.S2Model;
import dev.stray.client.cs2.skin.Composer;
import dev.stray.client.cs2.skin.KnifeMaterial;
import dev.stray.client.item.ItemIds;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * CS2 knives in the player's hand. Everything is read from the player's own CS2 install
 * on a background thread; the finished knife (mesh, baked skin, animations) is swapped in
 * on the main thread.
 */
public final class Cs2Knives {
	public static final int SKIN_SIZE = 1024;

	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Stray CS2 loader");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});

	/** A knife ready to draw. */
	public static final class Knife {
		public final String id;
		public final String key;
		public final S2Model model;
		public final Pose pose;
		/** By name, in name order. */
		public final TreeMap<String, NmClip> clips;
		final Composer.Result skin;
		/** This knife's own textures (so several built knives can be drawn without re-uploading). */
		public final Identifier albedoId;
		public final Identifier materialId;
		public final Identifier bladeId;
		boolean uploaded;

		private int[][] bladeTriangles;
		/** The blade mask is checked in this many cells per side. */
		private static final int CELLS = 64;

		/**
		 * Per model part, the first index of every triangle that can show the blade shader: its
		 * UV bounds touch texels the blade mask keeps (the fill pass discards everything else, so
		 * skipping the rest changes nothing on screen).
		 */
		public synchronized int[][] bladeTriangles() {
			if (bladeTriangles != null) {
				return bladeTriangles;
			}
			boolean[] keep = new boolean[CELLS * CELLS];
			int n = skin.size;
			for (int i = 0; i < n * n; i++) {
				if (bladeAlpha(skin, i) < 16) {
					continue;
				}
				int cx = i % n * CELLS / n;
				int cy = i / n * CELLS / n;
				// dilate by one cell for texture filtering at cell edges
				for (int ey = Math.max(0, cy - 1); ey <= Math.min(CELLS - 1, cy + 1); ey++) {
					for (int ex = Math.max(0, cx - 1); ex <= Math.min(CELLS - 1, cx + 1); ex++) {
						keep[ey * CELLS + ex] = true;
					}
				}
			}
			int[][] out = new int[model.parts.size()][];
			for (int pi = 0; pi < out.length; pi++) {
				S2Model.Part part = model.parts.get(pi);
				int[] idx = part.indices;
				int[] list = new int[idx.length / 3];
				int count = 0;
				for (int t = 0; t + 2 < idx.length; t += 3) {
					if (part.uv == null || touches(keep, part.uv, idx, t)) {
						list[count++] = t;
					}
				}
				out[pi] = Arrays.copyOf(list, count);
			}
			bladeTriangles = out;
			return out;
		}

		/** Whether the UV bounds of the triangle at {@code t} touch a kept cell. */
		private static boolean touches(boolean[] keep, float[] uv, int[] idx, int t) {
			float u0 = Float.MAX_VALUE;
			float v0 = Float.MAX_VALUE;
			float u1 = -Float.MAX_VALUE;
			float v1 = -Float.MAX_VALUE;
			for (int k = 0; k < 3; k++) {
				float u = uv[idx[t + k] * 2];
				float v = uv[idx[t + k] * 2 + 1];
				u0 = Math.min(u0, u);
				v0 = Math.min(v0, v);
				u1 = Math.max(u1, u);
				v1 = Math.max(v1, v);
			}
			if (u0 < 0f || v0 < 0f || u1 > 1f || v1 > 1f) {
				return true; // wrapped UVs: keep, to be safe
			}
			for (int cy = cell(v0); cy <= cell(v1); cy++) {
				for (int cx = cell(u0); cx <= cell(u1); cx++) {
					if (keep[cy * CELLS + cx]) {
						return true;
					}
				}
			}
			return false;
		}

		private static int cell(float uv) {
			return Math.min(CELLS - 1, (int) (uv * CELLS));
		}

		Knife(String id, String key, S2Model model, Pose pose, TreeMap<String, NmClip> clips, Composer.Result skin) {
			String tag = Integer.toHexString(key.hashCode()) + Integer.toHexString(System.identityHashCode(this));
			this.albedoId = Stray.id("cs2/k/" + tag + "/albedo");
			this.materialId = Stray.id("cs2/k/" + tag + "/material");
			this.bladeId = Stray.id("cs2/k/" + tag + "/blade");
			this.id = id;
			this.key = key;
			this.model = model;
			this.pose = pose;
			this.clips = clips;
			this.skin = skin;
		}

		private Matrix4f[] rest;

		/** Bone matrices for the knife at rest in its own model space (no viewmodel rig). */
		public synchronized Matrix4f[] restSkin() {
			if (rest == null) {
				rest = new Matrix4f[Math.max(1, model.bones.size())];
				for (int i = 0; i < rest.length; i++) {
					rest[i] = new Matrix4f();
				}
			}
			return rest;
		}

		/** The clip whose name starts with the prefix, preferring the plainest (shortest, then first) name. */
		public NmClip clip(String prefix) {
			String best = null;
			for (String name : clips.keySet()) {
				if (name.startsWith(prefix) && (best == null || name.length() < best.length())) {
					best = name;
				}
			}
			return best == null ? null : clips.get(best);
		}

		/** Inspect variants (lookat01, lookat02, ...), skipping the draw-into-inspect ones. */
		public List<NmClip> inspects() {
			List<NmClip> out = new ArrayList<>();
			for (Map.Entry<String, NmClip> clip : clips.entrySet()) {
				if (clip.getKey().startsWith("lookat") && !clip.getKey().contains("_draw")) {
					out.add(clip.getValue());
				}
			}
			return out;
		}
	}

	private static volatile Cs2Library library;
	private static volatile boolean opening;
	private static volatile String status = "";
	private static String libraryPath;
	private static Knife current;
	private static NmSkeleton viewmodel;
	private static boolean wasInspect;

	private Cs2Knives() {
	}

	public static Cs2Library library() {
		return library;
	}

	public static String status() {
		return status;
	}

	public static boolean enabled() {
		return StrayConfig.get().cs2KnifeEnabled;
	}

	/** True when the held stack should be drawn as the CS2 knife. */
	public static boolean applies(ItemStack stack) {
		return enabled() && library != null && matches(stack);
	}

	/** Whether the Apply-to rule picks this stack (regardless of whether a knife is loaded). */
	public static boolean matches(ItemStack stack) {
		String rule = StrayConfig.get().cs2ApplyTo;
		if ("empty".equals(rule)) {
			return stack == null || stack.isEmpty();
		}
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		if ("held".equals(rule) || stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES)) {
			return true;
		}
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		return id.endsWith("_sword") || id.endsWith("_axe");
	}

	public static String key() {
		StrayConfig c = StrayConfig.get();
		return c.cs2Knife + "|" + c.cs2Finish + "|" + c.cs2Seed + "|" + Math.round(c.cs2Wear * 10000f);
	}

	/** The last few built knives, so switching between swords with different skins is instant. */
	private static final Map<String, Knife> CACHE = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Knife> eldest) {
			if (size() > 12) {
				release(eldest.getValue());
				return true;
			}
			return false;
		}
	};
	/** Builds in flight, by knife key (one worker, so they run one after another). */
	private static final Map<String, CompletableFuture<Knife>> BUILDING = new HashMap<>();

	private static void release(Knife knife) {
		if (knife == current) {
			return;
		}
		var textures = Minecraft.getInstance().getTextureManager();
		textures.release(knife.albedoId);
		textures.release(knife.materialId);
		textures.release(knife.bladeId);
		knife.uploaded = false;
		KnifeGpu.release(knife);
	}

	private static String keyFor(StrayConfig.Cs2Skin s) {
		return s.knife + "|" + (s.finish == null ? "" : s.finish) + "|" + s.seed + "|" + Math.round(s.wear * 10000f);
	}

	/** The skin a held stack should show right now (the edited one for the active sword). */
	private static StrayConfig.Cs2Skin skinFor(ItemStack stack) {
		StrayConfig c = StrayConfig.get();
		if (!c.cs2PerSword || c.cs2DefaultSkin == null) {
			return selection(c);
		}
		String sk = matches(stack) && !"empty".equals(c.cs2ApplyTo) ? swordKey(stack) : null;
		if (Objects.equals(sk, activeSword)) {
			return selection(c);
		}
		return sk == null ? c.cs2DefaultSkin : c.cs2SwordSkins.getOrDefault(sk, inherited(c, sk, ItemIds.idOf(stack)));
	}

	/**
	 * The knife to draw for this held stack, decided when it is drawn (not on the next tick), so
	 * switching between swords with different skins never shows the previous one. Null while that
	 * knife is still being built.
	 */
	public static Knife forStack(ItemStack stack) {
		if (library == null) {
			return null;
		}
		String key = keyFor(skinFor(stack));
		Knife k = CACHE.get(key);
		if (k == null && current != null && current.key.equals(key)) {
			k = current;
		}
		if (k != null && !k.uploaded) {
			upload(k);
		}
		return k;
	}

	/** Key of the sword whose skin is in the config fields right now (null = the default skin), and its item id. */
	private static String activeSword;
	private static String activeItem;
	private static String activeSwordName;

	/** Display name of the sword being edited in per-sword mode, or null for the default skin. */
	public static String activeSwordName() {
		return StrayConfig.get().cs2PerSword ? activeSwordName : null;
	}

	/** A sword's identity: its own UUID, so two of the same sword differ; its item id when it has none. */
	public static String swordKey(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return null;
		}
		// Cached per stack (no NBT copy): this runs every frame.
		String uuid = ItemIds.uuidOf(stack);
		return uuid != null ? "uuid:" + uuid : ItemIds.idOf(stack);
	}

	/** What a sword without a skin of its own shows: one picked for its item id (they were kept that way before), else the default. */
	private static StrayConfig.Cs2Skin inherited(StrayConfig c, String key, String item) {
		return item == null || item.equals(key) ? c.cs2DefaultSkin : c.cs2SwordSkins.getOrDefault(item, c.cs2DefaultSkin);
	}

	private static StrayConfig.Cs2Skin selection(StrayConfig c) {
		return new StrayConfig.Cs2Skin(c.cs2Knife, c.cs2Finish, c.cs2Seed, c.cs2Wear);
	}

	private static void apply(StrayConfig c, StrayConfig.Cs2Skin s) {
		if (s == null) {
			return;
		}
		c.cs2Knife = s.knife == null ? c.cs2Knife : s.knife;
		c.cs2Finish = s.finish == null ? "" : s.finish;
		c.cs2Seed = s.seed;
		c.cs2Wear = s.wear;
	}

	/**
	 * Per-sword mode keeps the config's knife fields pointing at the held sword's skin: when the
	 * held sword changes, the edited skin is stored for the old one and the new one's is loaded
	 * (swords without their own skin use the default). Turning the mode off restores the default.
	 */
	private static boolean activeRestored;

	private static void syncPerSword(Minecraft client) {
		StrayConfig c = StrayConfig.get();
		if (!activeRestored) {
			// The knife fields were saved holding this sword's skin: without this, the first switch
			// after a restart stored it as the default (and other swords then showed it).
			activeRestored = true;
			activeSword = c.cs2PerSword ? c.cs2ActiveSword : null;
			activeItem = c.cs2PerSword ? c.cs2ActiveSwordItem : null;
		}
		if (c.cs2DefaultSkin == null) {
			c.cs2DefaultSkin = selection(c);
		}
		if (!c.cs2PerSword) {
			if (activeSword != null) {
				stash(c, activeSword, activeItem);
				apply(c, c.cs2DefaultSkin);
				activeSword = null;
				activeItem = null;
				activeSwordName = null;
			}
			c.cs2ActiveSword = null;
			c.cs2ActiveSwordItem = null;
			c.cs2DefaultSkin = selection(c);
			return;
		}
		ItemStack held = client.player == null ? ItemStack.EMPTY : client.player.getMainHandItem();
		String key = matches(held) ? swordKey(held) : null;
		if (key != null && "empty".equals(c.cs2ApplyTo)) {
			key = null;
		}
		if (Objects.equals(key, activeSword)) {
			if (key != null && activeSwordName == null) {
				activeSwordName = held.getHoverName().getString();
			}
			return;
		}
		stash(c, activeSword, activeItem);
		String item = key == null ? null : ItemIds.idOf(held);
		apply(c, key == null ? c.cs2DefaultSkin : c.cs2SwordSkins.getOrDefault(key, inherited(c, key, item)));
		activeSword = key;
		activeItem = item;
		c.cs2ActiveSwordItem = item;
		c.cs2ActiveSword = key;
		activeSwordName = key == null ? null : held.getHoverName().getString();
	}

	private static void stash(StrayConfig c, String key, String item) {
		StrayConfig.Cs2Skin now = selection(c);
		if (key == null) {
			c.cs2DefaultSkin = now;
		} else if (now.equals(inherited(c, key, item))) {
			c.cs2SwordSkins.remove(key);
		} else {
			c.cs2SwordSkins.put(key, now);
		}
	}

	/** Called every client tick. */
	public static void tick(Minecraft client) {
		StrayConfig c = StrayConfig.get();
		if (!c.cs2KnifeEnabled) {
			return;
		}
		boolean inspect = client.gui.screen() == null && StrayClient.menuKeyHeld(c.cs2InspectKey);
		if (inspect && !wasInspect) {
			Cs2Viewmodel.inspect();
		}
		wasInspect = inspect;
		ensureLibrary();
		if (library == null) {
			return;
		}
		syncPerSword(client);
		String key = key();
		// Finished builds join the cache.
		for (var it = BUILDING.entrySet().iterator(); it.hasNext(); ) {
			var e = it.next();
			if (!e.getValue().isDone()) {
				continue;
			}
			it.remove();
			Knife knife = e.getValue().getNow(null);
			if (knife != null) {
				CACHE.put(knife.key, knife);
			}
		}
		Knife ready = CACHE.get(key);
		if (ready != null) {
			current = ready;
		}
		// Wanted: the edited skin, plus every sword in the hotbar (per-sword mode), so switching is instant.
		LinkedHashMap<String, StrayConfig.Cs2Skin> wanted = new LinkedHashMap<>();
		wanted.put(key, selection(c));
		if (c.cs2PerSword && client.player != null) {
			var inv = client.player.getInventory();
			for (int i = 0; i < 9; i++) {
				ItemStack st = inv.getItem(i);
				if (matches(st)) {
					StrayConfig.Cs2Skin s = skinFor(st);
					wanted.putIfAbsent(keyFor(s), s);
				}
			}
		}
		for (var e : wanted.entrySet()) {
			String k = e.getKey();
			if (CACHE.containsKey(k) || BUILDING.containsKey(k) || (current != null && current.key.equals(k))) {
				continue;
			}
			StrayConfig.Cs2Skin s = e.getValue();
			BUILDING.put(k, CompletableFuture.supplyAsync(() -> build(k, s.knife, s.finish == null ? "" : s.finish, s.seed, s.wear), WORKER));
		}
		status = CACHE.containsKey(key) ? "" : "Building knife...";
	}

	private static void ensureLibrary() {
		String path = StrayConfig.get().cs2Path;
		if (opening || library != null && Objects.equals(path, libraryPath)) {
			return;
		}
		opening = true;
		status = "Looking for Counter-Strike 2...";
		CompletableFuture.runAsync(() -> {
			try {
				// A local build may carry the data in the jar; release builds download it once from
				// the repository's cs2-data branch. A CS2 install is the last fallback.
				Cs2Library lib = openBundled();
				if (lib == null) {
					lib = openDownloaded();
				}
				if (lib == null) {
					lib = Cs2Library.open(path);
				}
				if (lib == null) {
					status = "Could not get the knife data. Check your connection, then reopen the knife menu.";
				} else {
					Resource skel = lib.assets().resource("animation/skeletons/characters/viewmodel.vnmskel");
					viewmodel = skel == null ? null : new NmSkeleton(skel);
					StrayConfig cfg = StrayConfig.get();
					if (!lib.knives().containsKey(cfg.cs2Knife)) {
						// A knife that is no longer offered (e.g. the default knives): fall back to the Karambit.
						cfg.cs2Knife = "weapon_knife_karambit";
						cfg.cs2Finish = "";
					}
					status = "";
				}
				library = lib;
				libraryPath = path;
			} catch (RuntimeException e) {
				status = "Could not read Counter-Strike 2: " + e.getMessage();
				Stray.LOGGER.warn("CS2 knives: could not open the install", e);
			} finally {
				opening = false;
			}
		}, WORKER);
	}

	/** The pack bundled in the jar, unpacked once to config/stray/cs2.pack. */
	private static Cs2Library openBundled() {
		try (InputStream in = Cs2Knives.class.getResourceAsStream("/assets/stray/cs2/cs2.pack")) {
			if (in == null) {
				return null;
			}
			Path out = packFile();
			Files.createDirectories(out.getParent());
			Path stamp = out.resolveSibling("cs2.pack.version");
			String version = Cs2Knives.class.getPackage().getImplementationVersion() + ":" + packSize();
			if (!Files.isRegularFile(out) || !Files.isRegularFile(stamp) || !version.equals(Files.readString(stamp))) {
				status = "Unpacking CS2 data...";
				Path tmp = out.resolveSibling("cs2.pack.tmp");
				Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
				Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
				Files.writeString(stamp, version);
			}
			return openPack(out);
		} catch (IOException | RuntimeException e) {
			Stray.LOGGER.warn("CS2 knives: bundled data could not be opened", e);
			return null;
		}
	}

	private static Path packFile() {
		return FabricLoader.getInstance().getConfigDir().resolve("stray/cs2.pack");
	}

	private static Cs2Library openPack(Path file) throws IOException {
		Cs2Pack pack = new Cs2Pack(file);
		return new Cs2Library(null, pack.paths(), pack.assets());
	}

	private static HttpRequest dataRequest(String file, Duration timeout) {
		return HttpRequest.newBuilder(URI.create(DATA_URL + file)).timeout(timeout).build();
	}

	private static final String DATA_URL = "https://raw.githubusercontent.com/camberX/Stray/cs2-data/";

	/**
	 * The knife data from the cs2-data branch: a manifest (cs2.json) plus the pack in parts under
	 * 100 MB. Downloaded once to config/stray/cs2.pack and refreshed when the manifest's hash
	 * changes; an existing copy is used as-is when offline.
	 */
	private static Cs2Library openDownloaded() {
		Path out = packFile();
		Path stamp = out.resolveSibling("cs2.pack.sha256");
		try {
			Files.createDirectories(out.getParent());
			HttpClient http = HttpClient.newBuilder()
				.followRedirects(HttpClient.Redirect.NORMAL)
				.connectTimeout(Duration.ofSeconds(15))
				.build();
			JsonObject manifest = null;
			try {
				var res = http.send(dataRequest("cs2.json", Duration.ofSeconds(20)), HttpResponse.BodyHandlers.ofString());
				if (res.statusCode() == 200) {
					manifest = JsonParser.parseString(res.body()).getAsJsonObject();
				}
			} catch (IOException | InterruptedException | RuntimeException e) {
				Stray.LOGGER.warn("CS2 knives: could not reach the knife data manifest", e);
			}
			boolean have = Files.isRegularFile(out);
			if (manifest != null) {
				String sha = manifest.get("sha256").getAsString();
				if (!have || !Files.isRegularFile(stamp) || !sha.equalsIgnoreCase(Files.readString(stamp).trim())) {
					long total = manifest.get("size").getAsLong();
					Path tmp = out.resolveSibling("cs2.pack.download");
					MessageDigest digest = MessageDigest.getInstance("SHA-256");
					long done = 0;
					try (OutputStream os = Files.newOutputStream(tmp)) {
						for (var part : manifest.getAsJsonArray("parts")) {
							var res = http.send(dataRequest(part.getAsString(), Duration.ofMinutes(10)), HttpResponse.BodyHandlers.ofInputStream());
							if (res.statusCode() != 200) {
								throw new IOException("HTTP " + res.statusCode() + " for " + part.getAsString());
							}
							try (InputStream in = res.body()) {
								byte[] buf = new byte[1 << 16];
								int n;
								while ((n = in.read(buf)) > 0) {
									os.write(buf, 0, n);
									digest.update(buf, 0, n);
									done += n;
									status = String.format(Locale.ROOT, "Downloading knife data... %d / %d MB", done >> 20, total >> 20);
								}
							}
						}
					}
					if (!HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(sha)) {
						Files.deleteIfExists(tmp);
						throw new IOException("knife data download is corrupt");
					}
					Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
					Files.writeString(stamp, sha);
					have = true;
				}
			}
			return have ? openPack(out) : null;
		} catch (IOException | NoSuchAlgorithmException | InterruptedException | RuntimeException e) {
			Stray.LOGGER.warn("CS2 knives: knife data could not be downloaded", e);
			return null;
		}
	}

	private static long packSize() {
		try {
			return Cs2Knives.class.getResource("/assets/stray/cs2/cs2.pack").openConnection().getContentLengthLong();
		} catch (IOException e) {
			return -1;
		}
	}

	private static Knife build(String key, String knifeId, String finish, int seed, float wear) {
		try {
			Cs2Library lib = library;
			Cs2Library.Knife info = lib.knives().get(knifeId);
			if (info == null) {
				info = lib.knives().values().stream().findFirst().orElse(null);
			}
			if (info == null) {
				status = "No knives found in Counter-Strike 2.";
				return null;
			}
			S2Model model = new S2Model(lib.assets().resource(info.model()));
			KnifeMaterial material = new KnifeMaterial(lib.assets(), model.parts.get(0).material);
			Composer.Result skin = Composer.compose(lib.assets(), material, lib.kit(finish), seed, wear, SKIN_SIZE);
			NmSkeleton knifeSkeleton = null;
			String knifeSkeletonId = null;
			for (String ref : lib.assets().resource(info.model()).externalRefs().values()) {
				if (ref.endsWith(".vnmskel")) {
					knifeSkeletonId = ref;
					Resource r = lib.assets().resource(ref);
					knifeSkeleton = r == null ? null : new NmSkeleton(r);
				}
			}
			TreeMap<String, NmClip> clips = new TreeMap<>();
			String folder = "animation/anims/viewmodel/knife/" + info.model().replaceAll("^.*/(knife_[a-z0-9_]+)/[^/]+$", "$1") + "/";
			if (viewmodel != null) {
				for (String path : lib.list(folder)) {
					String name = path.substring(folder.length());
					if (!name.endsWith(".vnmclip_c") || name.contains("/")) {
						continue;
					}
					Resource r = lib.assets().resource(path);
					if (r != null) {
						clips.put(name.replace(".vnmclip_c", "").toLowerCase(Locale.ROOT), new NmClip(r));
					}
				}
			}
			Pose pose = viewmodel == null ? null : new Pose(viewmodel, knifeSkeleton, model).withKnifeSkeletonId(knifeSkeletonId);
			return new Knife(info.id(), key, model, pose, clips, skin);
		} catch (RuntimeException e) {
			status = "Could not build the knife: " + e.getMessage();
			Stray.LOGGER.warn("CS2 knives: build failed", e);
			return null;
		}
	}

	/** Blade mask for the held item shader: metal (paintable) parts are opaque. */
	private static int bladeAlpha(Composer.Result skin, int i) {
		return Math.max(skin.material[i * 4 + 3] & 0xFF, skin.material[i * 4 + 1] & 0xFF);
	}

	private static void upload(Knife knife) {
		Composer.Result skin = knife.skin;
		int n = skin.size;
		NativeImage albedo = new NativeImage(n, n, false);
		NativeImage material = new NativeImage(n, n, false);
		NativeImage blade = new NativeImage(n, n, false);
		for (int i = 0; i < n * n; i++) {
			int x = i % n;
			int y = i / n;
			albedo.setPixel(x, y, skin.albedo[i]);
			int r = skin.material[i * 4] & 0xFF;
			int g = skin.material[i * 4 + 1] & 0xFF;
			int b = skin.material[i * 4 + 2] & 0xFF;
			int a = skin.material[i * 4 + 3] & 0xFF;
			// Alpha carries the paint mask so the knife shader can leave the blade to the blade shader.
			material.setPixel(x, y, (a << 24) | (r << 16) | (g << 8) | b);
			blade.setPixel(x, y, (bladeAlpha(skin, i) << 24) | 0xFFFFFF);
		}
		var textures = Minecraft.getInstance().getTextureManager();
		textures.register(knife.albedoId, new DynamicTexture(() -> "stray-cs2-albedo", albedo));
		textures.register(knife.materialId, new DynamicTexture(() -> "stray-cs2-material", material));
		textures.register(knife.bladeId, new DynamicTexture(() -> "stray-cs2-blade", blade));
		knife.uploaded = true;
	}
}
