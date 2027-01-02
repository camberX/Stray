package dev.stray.client.account;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.Blaze3D;
import dev.stray.Stray;
import dev.stray.client.account.MicrosoftAuth.Session;
import dev.stray.client.util.SafeFiles;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.raphimc.minecraftauth.msa.data.MsaConstants;
import net.raphimc.minecraftauth.msa.data.MsaEnvironment;
import net.raphimc.minecraftauth.msa.model.MsaDeviceCode;

import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Saved Microsoft and session accounts. Tokens live in AppData, shared across
 * instances, not in the instance config folder or stray.json.
 */
public final class AccountStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path PATH = sharedDir().resolve("accounts.json");
	private static final AtomicBoolean BUSY = new AtomicBoolean(false);
	private static final List<Entry> ACCOUNTS = new ArrayList<>();
	private static SessionApplier.Snapshot launcher;
	private static volatile String deviceUrl;
	private static volatile UUID lastFailedId;

	private AccountStore() {
	}

	public static void load() {
		ACCOUNTS.clear();
		if (!Files.isRegularFile(PATH) || readEntries(PATH, ACCOUNTS)) {
			absorbInstance();
		}
		pinFavorites();
	}

	/**
	 * One shared file under {@code %APPDATA%/Stray}. Other systems use the
	 * equivalent user data folder.
	 */
	private static Path sharedDir() {
		String appdata = System.getenv("APPDATA");
		if (appdata != null && !appdata.isBlank()) {
			return Path.of(appdata, "Stray");
		}
		String home = System.getProperty("user.home", ".");
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		if (os.contains("mac")) {
			return Path.of(home, "Library", "Application Support", "Stray");
		}
		String xdg = System.getenv("XDG_DATA_HOME");
		if (xdg != null && !xdg.isBlank()) {
			return Path.of(xdg, "stray");
		}
		return Path.of(home, ".local", "share", "stray");
	}

	private static Path instanceFile() {
		return FabricLoader.getInstance().getConfigDir().resolve("stray").resolve("accounts.json");
	}

	private static boolean readEntries(Path path, List<Entry> into) {
		try (Reader reader = Files.newBufferedReader(path)) {
			JsonElement parsed = JsonParser.parseReader(reader);
			if (!parsed.isJsonObject()) {
				return false;
			}
			JsonArray list = parsed.getAsJsonObject().getAsJsonArray("accounts");
			if (list == null) {
				return true;
			}
			for (JsonElement element : list) {
				Entry entry = element.isJsonObject() ? Entry.fromJson(element.getAsJsonObject()) : null;
				if (entry != null && !contains(into, entry.uuid)) {
					into.add(entry);
				}
			}
			return true;
		} catch (Exception exception) {
			Stray.LOGGER.warn("Could not read accounts.json ({}), kept as .bad", path, exception);
			SafeFiles.keepBroken(path);
			return false;
		}
	}

	/**
	 * Copies accounts out of this instance into AppData, then removes the
	 * instance file. Accounts already in AppData are kept.
	 */
	private static void absorbInstance() {
		Path legacy = instanceFile();
		List<Entry> extra = new ArrayList<>();
		if (!Files.isRegularFile(legacy) || sameFile(legacy, PATH) || !readEntries(legacy, extra)) {
			return;
		}
		extra.removeIf(entry -> contains(ACCOUNTS, entry.uuid));
		ACCOUNTS.addAll(extra);
		if (!extra.isEmpty() || !Files.isRegularFile(PATH)) {
			pinFavorites();
			if (!save()) {
				return;
			}
		}
		try {
			Files.deleteIfExists(legacy);
			Stray.LOGGER.info("Account list now lives at {}", PATH);
		} catch (IOException exception) {
			Stray.LOGGER.warn("Could not remove the instance accounts.json", exception);
		}
	}

	private static boolean contains(List<Entry> entries, UUID uuid) {
		return entries.stream().anyMatch(entry -> entry.uuid.equals(uuid));
	}

	private static boolean sameFile(Path left, Path right) {
		Path a = left.toAbsolutePath().normalize();
		Path b = right.toAbsolutePath().normalize();
		try {
			return a.equals(b) || Files.isSameFile(left, right);
		} catch (IOException exception) {
			return false;
		}
	}

	public static List<Entry> accounts() {
		return List.copyOf(ACCOUNTS);
	}

	public static boolean busy() {
		return BUSY.get();
	}

	public static String deviceUrl() {
		return deviceUrl;
	}

	public static UUID lastFailedId() {
		return lastFailedId;
	}

	public static String currentName() {
		User user = currentUser();
		return user == null ? "" : user.getName();
	}

	public static UUID currentId() {
		User user = currentUser();
		return user == null ? null : user.getProfileId();
	}

	private static User currentUser() {
		Minecraft client = Minecraft.getInstance();
		return client == null ? null : client.getUser();
	}

	public static void rememberLauncher(Minecraft client) {
		if (launcher == null && client != null && client.getUser() != null) {
			launcher = SessionApplier.snapshot(client);
		}
	}

	public static void restoreLauncher(Consumer<String> status) {
		Minecraft client = Minecraft.getInstance();
		if (launcher == null) {
			status.accept("No launcher account stored.");
			return;
		}
		client.execute(() -> {
			try {
				SessionApplier.restore(client, launcher);
				lastFailedId = null;
				status.accept("Restored " + client.getUser().getName() + ".");
			} catch (Exception exception) {
				UUID current = currentId();
				if (current != null) {
					lastFailedId = current;
				}
				status.accept(fail(exception));
			}
		});
	}

	/** Marks a sign-in as running, or says that one already is. */
	private static boolean claim(Consumer<String> status) {
		boolean free = BUSY.compareAndSet(false, true);
		if (!free) {
			status.accept("A sign-in is already running.");
		}
		return free;
	}

	/** Runs a claimed sign-in on its own thread and frees the claim when it is over. */
	private static void start(String thread, Consumer<String> status, SignIn job) {
		Thread.ofPlatform().daemon().name(thread).start(() -> {
			try {
				job.run();
			} catch (Exception exception) {
				status.accept(fail(exception));
			} finally {
				deviceUrl = null;
				BUSY.set(false);
			}
		});
	}

	private interface SignIn {
		void run() throws Exception;
	}

	public static void addMicrosoft(Consumer<String> status) {
		if (!claim(status)) {
			return;
		}
		status.accept("Asking Microsoft for a device code…");
		start("stray-ms-login", status, () -> {
			Session session = MicrosoftAuth.loginDeviceCode(code -> onDeviceCode(code, status));
			replace(session, true);
			login(session, status);
		});
	}

	public static void importPrism(Consumer<String> status) {
		if (!claim(status)) {
			return;
		}
		Path file = PrismAccounts.file(Minecraft.getInstance());
		if (file == null) {
			BUSY.set(false);
			status.accept("No Prism accounts.json found.");
			return;
		}
		status.accept("Importing Prism accounts…");
		start("stray-prism-import", status, () -> importPrism(PrismAccounts.load(file), status));
	}

	private static void importPrism(List<PrismAccounts.Candidate> found, Consumer<String> status) throws Exception {
		if (found.isEmpty()) {
			status.accept("Prism has no Microsoft accounts.");
			return;
		}
		int added = 0;
		int retried = 0;
		int checked = 0;
		Session play = null;
		List<String> missed = new ArrayList<>();
		List<String> clientIds = clientIds(found);
		List<PrismAccounts.Candidate> work = new ArrayList<>(found);
		work.removeIf(candidate -> {
			int index = indexOf(candidate.uuid(), candidate.name());
			return index >= 0 && ACCOUNTS.get(index).kind == Kind.MICROSOFT;
		});
		int skipped = found.size() - work.size();
		if (work.isEmpty()) {
			status.accept("Prism is up to date. " + skipped + " already saved.");
			return;
		}
		status.accept("Checking " + work.size() + " Prism account" + (work.size() == 1 ? "" : "s") + "…");
		for (PrismAccounts.Candidate candidate : work) {
			if (checked > 0) {
				Thread.sleep(800L);
			}
			checked++;
			boolean known = indexOf(candidate.uuid(), candidate.name()) >= 0;
			try {
				Session session = importOne(candidate, clientIds);
				replace(session, false);
				if (known) {
					retried++;
				} else {
					added++;
					if (candidate.active() || play == null) {
						play = session;
					}
				}
				status.accept((known ? "Updated " : "Added ") + session.name()
					+ " (" + checked + "/" + work.size() + ")");
			} catch (Exception exception) {
				missed.add(candidate.name());
				Stray.LOGGER.warn("Could not import Prism account {}", candidate.name(), exception);
			}
		}
		save();
		if (play != null && skipped == 0) {
			login(play, status);
		}
		String done = prismSummary(added, retried, skipped, work.size());
		if (!missed.isEmpty()) {
			done += " Missed " + String.join(", ", missed) + ".";
		}
		status.accept(done);
	}

	/** The saved account with this id or name, -1 when there is none. */
	private static int indexOf(UUID uuid, String name) {
		for (int i = 0; i < ACCOUNTS.size(); i++) {
			Entry entry = ACCOUNTS.get(i);
			if (entry.uuid.equals(uuid) || entry.name.equalsIgnoreCase(name)) {
				return i;
			}
		}
		return -1;
	}

	private static String prismSummary(int added, int retried, int skipped, int checked) {
		List<String> parts = new ArrayList<>();
		if (added > 0) {
			parts.add("added " + added);
		}
		if (retried > 0) {
			parts.add("retried " + retried + " session");
		}
		if (skipped > 0) {
			parts.add("skipped " + skipped);
		}
		if (parts.isEmpty()) {
			return "Checked " + checked + " from Prism.";
		}
		return "Prism " + String.join(", ", parts) + ".";
	}

	private static List<String> clientIds(List<PrismAccounts.Candidate> found) {
		List<String> ids = new ArrayList<>();
		for (PrismAccounts.Candidate candidate : found) {
			addClientId(ids, candidate.clientId());
		}
		addClientId(ids, PrismAccounts.DEFAULT_CLIENT_ID);
		addClientId(ids, MsaConstants.JAVA_TITLE_ID);
		return ids;
	}

	private static void addClientId(List<String> ids, String id) {
		if (!id.isBlank() && ids.stream().noneMatch(id::equalsIgnoreCase)) {
			ids.add(id);
		}
	}

	private static Session importOne(PrismAccounts.Candidate candidate, List<String> clientIds) throws Exception {
		Exception last = null;
		if (!candidate.msaAccess().isBlank()
			&& (candidate.msaExpireMs() <= 0L || candidate.msaExpireMs() > System.currentTimeMillis() + 30_000L)) {
			try {
				return MicrosoftAuth.loginMsa(candidate);
			} catch (Exception exception) {
				last = exception;
			}
		}
		if (!candidate.refreshToken().isBlank()) {
			List<String> ids = new ArrayList<>();
			addClientId(ids, candidate.clientId());
			for (String id : clientIds) {
				addClientId(ids, id);
			}
			clients:
			for (String clientId : ids) {
				List<String> scopes = List.of(MsaConstants.SCOPE_TITLE_AUTH, MsaConstants.SCOPE_OFFLINE_ACCESS);
				List<MsaEnvironment> environments = List.of(MsaEnvironment.LIVE, MsaEnvironment.MICROSOFT_ONLINE_CONSUMERS);
				boolean title = MicrosoftAuth.titleClient(clientId);
				for (String scope : title ? scopes : scopes.reversed()) {
					for (MsaEnvironment environment : title ? environments : environments.reversed()) {
						try {
							return MicrosoftAuth.loginRefreshToken(candidate.refreshToken(), clientId, environment, scope);
						} catch (Exception exception) {
							last = exception;
							if (MicrosoftAuth.wrongClientId(exception)) {
								continue clients;
							}
						}
					}
				}
			}
		}
		if (!candidate.accessToken().isBlank()) {
			try {
				return MicrosoftAuth.fromAccessToken(candidate.accessToken());
			} catch (Exception exception) {
				return new Session(candidate.name(), candidate.uuid(), candidate.accessToken(), null);
			}
		}
		if (last != null) {
			throw last;
		}
		throw new IllegalStateException("Prism account " + candidate.name() + " has no usable token");
	}

	public static void addToken(String raw, Consumer<String> status) {
		String token = raw == null ? "" : raw.trim();
		if (token.isEmpty()) {
			status.accept("Paste a Microsoft refresh token or access token.");
			return;
		}
		if (!claim(status)) {
			return;
		}
		status.accept("Checking token…");
		start("stray-token-login", status, () -> {
			Session session = token.startsWith("M.")
				? MicrosoftAuth.loginRefreshToken(token)
				: MicrosoftAuth.fromAccessToken(token);
			replace(session, true);
			login(session, status);
		});
	}

	public static void switchTo(int index, Consumer<String> status) {
		if (index < 0 || index >= ACCOUNTS.size()) {
			status.accept("Account not found.");
			return;
		}
		if (!claim(status)) {
			return;
		}
		Entry entry = ACCOUNTS.get(index);
		lastFailedId = null;
		status.accept("Signing in as " + entry.name + "…");
		start("stray-account-switch", status, () -> {
			try {
				Session session = entry.refresh();
				replace(session, true);
				login(session, status);
			} catch (Exception exception) {
				lastFailedId = entry.uuid;
				throw exception;
			}
		});
	}

	/** The saved account with this id now goes by {@code name} (after a name change). */
	static void renamed(UUID id, String name) {
		for (int i = 0; i < ACCOUNTS.size(); i++) {
			Entry e = ACCOUNTS.get(i);
			if (e.uuid.equals(id)) {
				ACCOUNTS.set(i, e.with(name, e.favorite));
				save();
				return;
			}
		}
	}

	public static void remove(int index) {
		if (index < 0 || index >= ACCOUNTS.size()) {
			return;
		}
		ACCOUNTS.remove(index);
		save();
	}

	public static int toggleFavorite(int index) {
		if (index < 0 || index >= ACCOUNTS.size()) {
			return index;
		}
		Entry old = ACCOUNTS.remove(index);
		Entry next = old.with(old.name, !old.favorite);
		int dest = 0;
		while (!next.favorite && dest < ACCOUNTS.size() && ACCOUNTS.get(dest).favorite) {
			dest++;
		}
		ACCOUNTS.add(dest, next);
		save();
		return dest;
	}

	private static void pinFavorites() {
		ACCOUNTS.sort(Comparator.comparing(entry -> !entry.favorite));
	}

	private static void onDeviceCode(MsaDeviceCode code, Consumer<String> status) {
		deviceUrl = code.getDirectVerificationUri();
		Minecraft client = Minecraft.getInstance();
		if (client != null) {
			client.execute(() -> {
				client.keyboardHandler.setClipboard(code.getUserCode());
				try {
					//? if >=26.3 {
					Blaze3D.openUri(URI.create(code.getDirectVerificationUri()));
					//?} else {
					/*net.minecraft.util.Util.getPlatform().openUri(code.getDirectVerificationUri());*///?}
				} catch (Exception ignored) {
				}
			});
		}
		status.accept("Open Microsoft, code " + code.getUserCode() + " (copied).");
	}

	private static void login(Session session, Consumer<String> status) {
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> {
			try {
				rememberLauncher(client);
				SessionApplier.apply(client, session.name(), session.uuid(), session.accessToken());
				lastFailedId = null;
				status.accept("Playing as " + session.name() + ".");
			} catch (Exception exception) {
				lastFailedId = session.uuid();
				status.accept(fail(exception));
			}
		});
	}

	private static void replace(Session session, boolean write) {
		int index = indexOf(session.uuid(), session.name());
		boolean favorite = index >= 0 && ACCOUNTS.get(index).favorite;
		// Only a Microsoft sign-in comes with a manager that can renew it.
		Kind kind = session.authManager() == null ? Kind.SESSION : Kind.MICROSOFT;
		Entry next = new Entry(kind, session.name(), session.uuid(), session.accessToken(), session.authManager(), favorite);
		if (index >= 0) {
			ACCOUNTS.set(index, next);
		} else {
			ACCOUNTS.add(next);
		}
		if (write) {
			save();
		}
	}

	private static boolean save() {
		JsonObject root = new JsonObject();
		JsonArray list = new JsonArray();
		for (Entry entry : ACCOUNTS) {
			list.add(entry.toJson());
		}
		root.add("accounts", list);
		try {
			// Tokens: readable by your user only.
			SafeFiles.write(PATH, GSON.toJson(root), true);
			return true;
		} catch (IOException exception) {
			Stray.LOGGER.warn("Could not write accounts.json", exception);
			return false;
		}
	}

	private static String fail(Exception exception) {
		Throwable cause = exception;
		while (cause.getCause() != null && cause.getCause() != cause) {
			cause = cause.getCause();
		}
		String message = cause.getMessage();
		if (message == null || message.isBlank()) {
			message = exception.getClass().getSimpleName();
		}
		Stray.LOGGER.warn("Account sign-in failed", exception);
		return message;
	}

	public enum Kind {
		MICROSOFT,
		SESSION
	}

	public static final class Entry {
		public final Kind kind;
		public final String name;
		public final UUID uuid;
		public final boolean favorite;
		private final String accessToken;
		private final JsonObject authManager;

		Entry(Kind kind, String name, UUID uuid, String accessToken, JsonObject authManager, boolean favorite) {
			this.kind = kind;
			this.name = name;
			this.uuid = uuid;
			this.accessToken = accessToken;
			this.authManager = authManager;
			this.favorite = favorite;
		}

		Entry with(String name, boolean favorite) {
			return new Entry(kind, name, uuid, accessToken, authManager, favorite);
		}

		public String kindLabel() {
			return kind == Kind.MICROSOFT ? "Microsoft" : "Session";
		}

		public boolean active() {
			return uuid.equals(currentId());
		}

		Session refresh() throws Exception {
			if (kind == Kind.MICROSOFT && authManager != null) {
				return MicrosoftAuth.restore(authManager);
			}
			if (accessToken != null && !accessToken.isBlank()) {
				return MicrosoftAuth.fromAccessToken(accessToken);
			}
			throw new IllegalStateException("This account has no saved token");
		}

		JsonObject toJson() {
			JsonObject json = new JsonObject();
			json.addProperty("type", kind == Kind.MICROSOFT ? "microsoft" : "session");
			json.addProperty("name", name);
			json.addProperty("uuid", uuid.toString());
			if (favorite) {
				json.addProperty("favorite", true);
			}
			if (kind == Kind.MICROSOFT && authManager != null) {
				json.add("authManager", authManager);
			} else if (accessToken != null) {
				json.addProperty("accessToken", accessToken);
			}
			return json;
		}

		static Entry fromJson(JsonObject json) {
			try {
				String type = json.has("type") ? json.get("type").getAsString() : "microsoft";
				String name = json.get("name").getAsString();
				UUID uuid = UUID.fromString(json.get("uuid").getAsString());
				boolean favorite = json.has("favorite") && json.get("favorite").getAsBoolean();
				if ("session".equals(type)) {
					String token = json.get("accessToken").getAsString();
					return new Entry(Kind.SESSION, name, uuid, token, null, favorite);
				}
				JsonObject manager = json.getAsJsonObject("authManager");
				if (manager == null) {
					return null;
				}
				return new Entry(Kind.MICROSOFT, name, uuid, "", manager, favorite);
			} catch (Exception exception) {
				return null;
			}
		}
	}

}
