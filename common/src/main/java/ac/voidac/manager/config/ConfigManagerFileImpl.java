package ac.voidac.manager.config;

import ac.voidac.VoidAPI;
import ac.voidac.api.common.BasicReloadable;
import ac.voidac.api.config.ConfigManager;
import ac.voidac.manager.config.update.ConfigUpdater;
import ac.voidac.manager.config.update.VoidConfigSpecs;
import ac.voidac.utils.anticheat.LogUtil;
import github.scarsz.configuralize.DynamicConfig;
import github.scarsz.configuralize.Language;
import org.jetbrains.annotations.Nullable;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.logging.Logger;

public class ConfigManagerFileImpl implements ConfigManager, BasicReloadable {

    private final DynamicConfig config;
    private boolean initialized = false;

    public ConfigManagerFileImpl() {
        config = new DynamicConfig();
    }

    @Override
    public String getLanguageCode() {
        return config.getLanguage().getCode().toLowerCase(Locale.ROOT);
    }

    private File getConfigFile(String path) {
        return new File(VoidAPI.INSTANCE.getVoidPlugin().getDataFolder(), path);
    }

    /** Backend ids whose per-backend yml gets loaded + auto-updated alongside the user-facing files. */
    static final List<String> BACKEND_IDS = List.of("sqlite", "mysql", "postgres", "mongo", "redis");

    private void runConfigUpdates() {
        Logger logger = Logger.getLogger("void-config");
        ConfigUpdater updater = new ConfigUpdater(VoidAPI.class, logger);
        // Use the multi-file API so cross-file migrations (e.g. config.yml
        // v9 → v10 lifting history.database.* into database.yml + the
        // matching databases/<id>.yml) can target sibling files via
        // ctx.otherFile(...). punishments.yml is intentionally absent,
        // open-ended user-defined data, no schema versioning.
        Map<File, ConfigUpdater.Spec> batch = new LinkedHashMap<>();
        batch.put(getConfigFile("config.yml"), VoidConfigSpecs.mainConfig());
        batch.put(getConfigFile("discord.yml"), VoidConfigSpecs.discord());
        batch.put(getConfigFile("messages.yml"), VoidConfigSpecs.messages());
        batch.put(getConfigFile("database.yml"), VoidConfigSpecs.database());
        batch.put(getConfigFile("bridge.yml"), VoidConfigSpecs.bridge());
        for (String id : BACKEND_IDS) {
            batch.put(getConfigFile("databases/" + id + ".yml"), VoidConfigSpecs.backend(id));
        }
        // Pass the same language Configuralize resolved (after its own
        // all-or-nothing availability check above) so a zh operator gets
        // ZH-comment bundled defaults stamped on disk to match.
        String langCode = config.getLanguage().getCode().toLowerCase(Locale.ROOT);
        try {
            updater.updateAll(batch, langCode);
        } catch (Exception e) {
            LogUtil.warn("ConfigUpdater batch failed, loading on-disk files as-is: " + e);
        }
    }

    @Override
    public void reload() {
        VoidAPI.INSTANCE.getVoidPlugin().getDataFolder().mkdirs();
        if (!initialized) {
            initialized = true;
            config.addSource(VoidAPI.class, "config", getConfigFile("config.yml"));
            config.addSource(VoidAPI.class, "messages", getConfigFile("messages.yml"));
            config.addSource(VoidAPI.class, "discord", getConfigFile("discord.yml"));
            config.addSource(VoidAPI.class, "punishments", getConfigFile("punishments.yml"));
            // database.yml + per-backend files load through here too; their
            // keys are namespaced under `database:` / `<id>:` wrappers so
            // they don't collide with config.yml / discord.yml / each other
            // when Configuralize merges everything into one keyspace.
            config.addSource(VoidAPI.class, "database", getConfigFile("database.yml"));
            config.addSource(VoidAPI.class, "bridge", getConfigFile("bridge.yml"));
            for (String id : BACKEND_IDS) {
                config.addSource(VoidAPI.class, "databases/" + id, getConfigFile("databases/" + id + ".yml"));
            }
        }

        String languageCode = System.getProperty("user.language").toUpperCase(Locale.ROOT);

        try {
            config.setLanguage(Language.valueOf(languageCode));
        } catch (IllegalArgumentException ignored) { // not a valid language code
        }

        // Logic for system language
        if (!config.isLanguageAvailable(config.getLanguage())) {
            String lang = languageCode.toUpperCase(Locale.ROOT);
            LogUtil.info("Unknown user language " + lang + ".");
            LogUtil.info("If you fluently speak " + lang + " as well as English, contact blackowlzz and translate it!");
            config.setLanguage(Language.EN);
        }

        try {
            // Save bundled defaults BEFORE the updater runs so any cross-file
            // migration (e.g. config.yml v9 → v10 lifting history.database.*
            // into database.yml + databases/<id>.yml) can target files that
            // exist on disk. saveAllDefaults(false) is non-overwriting, the
            // operator's existing files keep their current content.
            config.saveAllDefaults(false);
        } catch (IOException e) {
            throw new RuntimeException("Failed to save default config files", e);
        }

        // Cross-version migrations run AFTER Configuralize creates any
        // missing files. Idempotent on already-current configs. Versioned
        // backups (<name>.v<oldVersion>.bak) preserve operator-rollback
        // evidence across stacked migration steps.
        runConfigUpdates();
        backfillLocalizedDefaults("config", List.of("debug-packet-exceptions"));
        backfillLocalizedDefaults("messages", List.of("verbose-join-reminder", "reloading", "reloaded", "reload-failed", "small-caps-language-warning"));
        addAutoTotemCheck();
        addAntiSpoofCheck();
        addAlertGroup("WallHit", "WallHit");
        addAlertGroup("AttributeSwap", "AttributeSwapA");

        try {
            config.loadAll();
        } catch (Exception e) {
            throw new RuntimeException("Failed to load config", e);
        }
    }

    private void upgrade() {
        File config = new File(VoidAPI.INSTANCE.getVoidPlugin().getDataFolder(), "config.yml");
        if (config.exists()) {
            try {
                String configString = new String(Files.readAllBytes(config.toPath()));

                int configVersion = configString.indexOf("config-version: ");

                if (configVersion != -1) {
                    String configStringVersion = configString.substring(configVersion + "config-version: ".length());
                    configStringVersion = configStringVersion.substring(0, !configStringVersion.contains("\n") ? configStringVersion.length() : configStringVersion.indexOf("\n"));
                    configStringVersion = configStringVersion.replaceAll("\\D", "");

                    configVersion = Integer.parseInt(configStringVersion);
                    // TODO: Do we have to hardcode this?
                    configString = configString.replaceAll("config-version: " + configStringVersion, "config-version: 9");
                    Files.write(config.toPath(), configString.getBytes());

                    upgradeModernConfig(config, configString, configVersion);
                } else {
                    removeLegacyTwoPointOne(config);
                }

            } catch (IOException e) {
                LogUtil.error("Failed to upgrade config file", e);
            }
        }
    }

    private void upgradeModernConfig(File config, String configString, int configVersion) throws IOException {
        if (configVersion < 1) {
            addMaxPing(config, configString);
        }
        if (configVersion < 2) {
            addMissingPunishments();
        }
        if (configVersion < 3) {
            addBaritoneCheck();
        }
        if (configVersion < 10) {
            addAutoTotemCheck();
        }
        if (configVersion < 4) {
            newOffsetNewDiscordConf(config, configString);
        }
        if (configVersion < 5) {
            fixBadPacketsAndAdjustPingConfig(config, configString);
        }
        if (configVersion < 6) {
            addSuperDebug(config, configString);
        }
        if (configVersion < 7) {
            removeAlertsOnJoin(config, configString);
        }
        if (configVersion < 8) {
            addPacketSpamThreshold(config, configString);
        }
        if (configVersion < 9) {
            newOffsetHandlingAntiKB(config, configString);
        }
    }

    private void removeLegacyTwoPointOne(File config) throws IOException {
        // If config doesn't have config-version, it's a legacy config
        Files.move(config.toPath(), new File(VoidAPI.INSTANCE.getVoidPlugin().getDataFolder(), "config-2.1.old.yml").toPath());
    }

    private void addMaxPing(File config, String configString) throws IOException {
        configString += "\n\n\n" +
                "# How long should players have until we keep them for timing out? Default = 2 minutes\n" +
                "max-ping: 120";

        Files.write(config.toPath(), configString.getBytes());
    }

    // TODO: Write conversion for this... I'm having issues with windows new lines
    private void addMissingPunishments() {
        File config = new File(VoidAPI.INSTANCE.getVoidPlugin().getDataFolder(), "punishments.yml");
        String configString;
        if (config.exists()) {
            try {
                configString = new String(Files.readAllBytes(config.toPath()));

                // If it works, it isn't stupid.  Only replace it if it exactly matches the default config.
                int commentIndex = configString.indexOf("  # As of 2.2.2 these are just placeholders, there are no Killaura/Aim/Autoclicker checks other than those that");
                if (commentIndex != -1) {

                    configString = configString.substring(0, commentIndex);
                    configString += "  Combat:\n" +
                            "    remove-violations-after: 300\n" +
                            "    checks:\n" +
                            "      - \"Killaura\"\n" +
                            "      - \"Aim\"\n" +
                            "    commands:\n" +
                            "      - \"20:40 [alert]\"\n" +
                            "  # As of 2.2.10, there are no AutoClicker checks and this is a placeholder. 2.3 will include AutoClicker checks.\n" +
                            "  Autoclicker:\n" +
                            "    remove-violations-after: 300\n" +
                            "    checks:\n" +
                            "      - \"Autoclicker\"\n" +
                            "    commands:\n" +
                            "      - \"20:40 [alert]\"\n";
                }

                Files.write(config.toPath(), configString.getBytes());
            } catch (IOException ignored) {
            }
        }
    }

    private void fixBadPacketsAndAdjustPingConfig(File config, String configString) {
        try {
            configString = configString.replaceAll("max-ping: \\d+", "max-transaction-time: 60");
            Files.write(config.toPath(), configString.getBytes());
        } catch (IOException ignored) {
        }

        File punishConfig = new File(VoidAPI.INSTANCE.getVoidPlugin().getDataFolder(), "punishments.yml");
        String punishConfigString;
        if (punishConfig.exists()) {
            try {
                punishConfigString = new String(Files.readAllBytes(punishConfig.toPath()));
                punishConfigString = punishConfigString.replace("commands:", "commands:");
                Files.write(punishConfig.toPath(), punishConfigString.getBytes());
            } catch (IOException ignored) {
            }
        }
    }

    private void addBaritoneCheck() {
        File config = new File(VoidAPI.INSTANCE.getVoidPlugin().getDataFolder(), "punishments.yml");
        String configString;
        if (config.exists()) {
            try {
                configString = new String(Files.readAllBytes(config.toPath()));
                configString = configString.replace("      - \"EntityControl\"\n", "      - \"EntityControl\"\n      - \"Baritone\"\n      - \"FastBreak\"\n");
                Files.write(config.toPath(), configString.getBytes());
            } catch (IOException ignored) {
            }
        }
    }

    private void addAutoTotemCheck() {
        File config = new File(VoidAPI.INSTANCE.getVoidPlugin().getDataFolder(), "punishments.yml");
        if (!config.exists()) {
            return;
        }

        try {
            String configString = new String(Files.readAllBytes(config.toPath()));
            Pattern autoTotemPattern = Pattern.compile("(?m)^  AutoTotem:\\s*$");
            if (autoTotemPattern.matcher(configString).find()) {
                return;
            }

            String autoTotemBlock = "\n  AutoTotem:\n" +
                    "    remove-violations-after: 300\n" +
                    "    checks:\n" +
                    "      - \"AutoTotem\"\n" +
                    "    commands:\n" +
                    "      - \"1:1 [alert]\"\n" +
                    "      - \"1:1 [log]\"\n" +
                    "      - \"1:1 [webhook]\"\n" +
                    "      - \"1:1 [proxy]\"\n";

            Pattern combatPattern = Pattern.compile("(?m)^  Combat:\\s*$");
            if (combatPattern.matcher(configString).find()) {
                configString = combatPattern.matcher(configString).replaceFirst(autoTotemBlock + "  Combat:");
            } else {
                configString = configString.trim() + autoTotemBlock + "\n";
            }

            Files.write(config.toPath(), configString.getBytes());
        } catch (IOException ignored) {
        }
    }

    private void backfillLocalizedDefaults(String resourceDirectory, List<String> keys) {
        File file = getConfigFile(resourceDirectory + ".yml");
        if (!file.exists()) return;
        String language = config.getLanguage().getCode().toLowerCase(Locale.ROOT);
        String resource = "/" + resourceDirectory + "/" + language + ".yml";
        if (VoidAPI.class.getResource(resource) == null) resource = "/" + resourceDirectory + "/en.yml";
        try (var stream = VoidAPI.class.getResourceAsStream(resource)) {
            if (stream == null) return;
            String before = Files.readString(file.toPath());
            String defaults = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            String after = ensureMissingRootDefaults(before, defaults, keys);
            if (before.equals(after)) return;
            var backup = file.toPath().resolveSibling(file.getName() + ".before-language-backfill.bak");
            if (!Files.exists(backup)) Files.copy(file.toPath(), backup);
            var temporary = Files.createTempFile(file.toPath().getParent(), "void-language-", ".tmp");
            try {
                Files.writeString(temporary, after);
                Files.move(temporary, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException e) {
            LogUtil.warn("Failed to add localized defaults to " + file.getName() + ": " + e.getMessage());
        }
    }

    static String ensureMissingRootDefaults(String input, String defaults, List<String> keys) {
        try {
            LoaderOptions options = new LoaderOptions();
            options.setAllowDuplicateKeys(false);
            Yaml yaml = new Yaml(new SafeConstructor(options));
            if (!(yaml.load(input) instanceof Map<?, ?> existing)
                    || !(yaml.load(defaults) instanceof Map<?, ?> bundled)) return input;
            if (existing.containsKey("config-flavor") && !"V2".equals(existing.get("config-flavor"))) return input;
            Map<String, Object> missing = new LinkedHashMap<>();
            for (String key : keys) {
                if (!existing.containsKey(key) && bundled.containsKey(key)) missing.put(key, bundled.get(key));
            }
            if (missing.isEmpty()) return input;
            String newline = input.contains("\r\n") ? "\r\n" : "\n";
            String result = input + newline + yaml.dumpAsMap(missing).replace("\n", newline);
            Map<Object, Object> expected = new LinkedHashMap<>(existing);
            expected.putAll(missing);
            return expected.equals(yaml.load(result)) ? result : input;
        } catch (RuntimeException e) {
            return input;
        }
    }

    private void addAntiSpoofCheck() {
        File config = new File(VoidAPI.INSTANCE.getVoidPlugin().getDataFolder(), "punishments.yml");
        if (!config.exists()) return;

        try {
            String configString = new String(Files.readAllBytes(config.toPath()));
            String migratedConfig = migrateAntiSpoofPunishmentConfig(configString);
            boolean modified = !migratedConfig.equals(configString);
            configString = migratedConfig;

            // Add AntiSpoof punishment group if missing
            Pattern antiSpoofPattern = Pattern.compile("(?m)^  AntiSpoof:\\s*$");
            if (!antiSpoofPattern.matcher(configString).find()) {
                String antiSpoofBlock = "\n  AntiSpoof:\n" +
                        "    remove-violations-after: 300\n" +
                        "    checks:\n" +
                        "      - \"AntiSpoof\"\n" +
                        "    commands:\n" +
                        "      - \"1:0 [alert]\"\n" +
                        "      - \"1:1 [log]\"\n" +
                        "      - \"1:0 [webhook]\"\n" +
                        "      - \"1:0 [proxy]\"\n";

                // Insert before Misc if it exists, otherwise append
                Pattern miscPattern = Pattern.compile("(?m)^  Misc:\\s*$");
                if (miscPattern.matcher(configString).find()) {
                    configString = miscPattern.matcher(configString).replaceFirst(antiSpoofBlock + "  Misc:");
                } else {
                    configString = configString.trim() + antiSpoofBlock + "\n";
                }
                modified = true;
            }

            if (modified) {
                Files.write(config.toPath(), configString.getBytes());
            }
        } catch (IOException ignored) {
        }
    }

    private void addAlertGroup(String group, String checkName) {
        File file = getConfigFile("punishments.yml");
        if (!file.exists()) return;
        try {
            String before = Files.readString(file.toPath());
            String after = ensureAlertGroup(before, group, checkName);
            if (before.equals(after)) return;
            var backup = file.toPath().resolveSibling("punishments.yml.before-" + group.toLowerCase(Locale.ROOT) + ".bak");
            if (!Files.exists(backup)) Files.copy(file.toPath(), backup);
            var temporary = Files.createTempFile(file.toPath().getParent(), "punishments-" + group.toLowerCase(Locale.ROOT) + "-", ".tmp");
            try {
                Files.writeString(temporary, after);
                Files.move(temporary, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
            LogUtil.info("Added the " + group + " alert group to punishments.yml");
        } catch (IOException e) {
            LogUtil.warn("Failed to add the " + group + " punishment group: " + e.getMessage());
        }
    }

    static String ensureAlertGroup(String input, String group, String checkName) {
        String check = checkName.toLowerCase(Locale.ROOT);
        try {
            Object document = new Yaml(new SafeConstructor(new LoaderOptions())).load(input);
            if (!(document instanceof Map<?, ?> root)
                    || !(root.get("Punishments") instanceof Map<?, ?> groups)) return input;
            for (var entry : groups.entrySet()) {
                if (group.equalsIgnoreCase(String.valueOf(entry.getKey()))) return input;
                if (!(entry.getValue() instanceof Map<?, ?> settings)
                        || !(settings.get("checks") instanceof List<?> checks)) continue;
                for (Object value : checks) {
                    if (!(value instanceof String selector)) continue;
                    selector = selector.toLowerCase(Locale.ROOT);
                    if (selector.startsWith("!")) selector = selector.substring(1);
                    if (check.contains(selector) || "unknown".contains(selector)) return input;
                }
            }
            var rootLine = Pattern.compile("(?m)^Punishments:[ \\t]*(?:#.*)?\\r?$").matcher(input);
            if (!rootLine.find()) return input;
            String newline = input.contains("\r\n") ? "\r\n" : "\n";
            String block = String.join(newline,
                    "  " + group + ":",
                    "    remove-violations-after: 300",
                    "    checks: [" + group + "]",
                    "    commands:",
                    "      - \"1:1 [alert]\"",
                    "      - \"1:1 [log]\"",
                    "      - \"5:5 [webhook]\"",
                    "      - \"5:5 [proxy]\"");
            int insertion = input.indexOf('\n', rootLine.start());
            if (insertion < 0) return input + newline + block + newline;
            return input.substring(0, insertion + 1) + block + newline + input.substring(insertion + 1);
        } catch (RuntimeException e) {
            return input;
        }
    }

    static String migrateAntiSpoofPunishmentConfig(String configString) {
        return configString.replace("      - \"1:0 kick %player% &cBlacklisted client detected\"\n", "")
                .replace("      - \"1:0 kick %player% &cBlacklisted client detected\"\r\n", "");
    }

    private void newOffsetNewDiscordConf(File config, String configString) throws IOException {
        configString = configString.replace("threshold: 0.0001", "threshold: 0.001"); // 1e-5 -> 1e-4 default flag level
        configString = configString.replace("threshold: 0.00001", "threshold: 0.001"); // 1e-6 -> 1e-4 antikb flag
        Files.write(config.toPath(), configString.getBytes());

        File discordFile = new File(VoidAPI.INSTANCE.getVoidPlugin().getDataFolder(), "discord.yml");

        if (discordFile.exists()) {
            try {
                String discordString = new String(Files.readAllBytes(discordFile.toPath()));
                discordString += "\nembed-color: \"#00FFFF\"\n" +
                        "violation-content:\n" +
                        "  - \"**Player**: %player%\"\n" +
                        "  - \"**Check**: %check%\"\n" +
                        "  - \"**Violations**: %violations%\"\n" +
                        "  - \"**Client Version**: %version%\"\n" +
                        "  - \"**Brand**: %brand%\"\n" +
                        "  - \"**Ping**: %ping%\"\n" +
                        "  - \"**TPS**: %tps%\"\n";
                Files.write(discordFile.toPath(), discordString.getBytes());
            } catch (IOException ignored) {
            }
        }
    }

    private void addSuperDebug(File config, String configString) throws IOException {
        // The default config didn't have this change
        configString = configString.replace("threshold: 0.0001", "threshold: 0.001"); // 1e-5 -> 1e-4 default flag level
        if (!configString.contains("experimental-checks")) {
            configString += "\n\n# Enables experimental checks\n" +
                    "experimental-checks: false\n\n";
        }
        configString += "\nverbose:\n" +
                "  print-to-console: false\n";
        Files.write(config.toPath(), configString.getBytes());

        File messageFile = new File(VoidAPI.INSTANCE.getVoidPlugin().getDataFolder(), "messages.yml");
        if (messageFile.exists()) {
            try {
                String messagesString = new String(Files.readAllBytes(messageFile.toPath()));
                messagesString += "\n\nupload-log: \"%prefix% &fDebug trace uploaded to: %url%\"\n" +
                        "upload-log-start: \"%prefix% &7Uploading trace... please wait\"\n" +
                        "upload-log-not-found: \"%prefix% &cNo trace found.\"\n" +
                        "upload-log-upload-failure: \"%prefix% &cThe trace could not be offered to the void; check console for details.\"\n";
                Files.write(messageFile.toPath(), messagesString.getBytes());
            } catch (IOException ignored) {
            }
        }
    }

    private void removeAlertsOnJoin(File config, String configString) throws IOException {
        configString = configString.replaceAll("  # Should players with void\\.alerts permission automatically enable alerts on join\\?\r?\n  enable-on-join: (?:true|false)\r?\n", ""); // en
        configString = configString.replaceAll("  # 管理员进入时是否自动开启警告？\r?\n  enable-on-join: (?:true|false)\r?\n", ""); // zh
        Files.write(config.toPath(), configString.getBytes());
    }

    private void addPacketSpamThreshold(File config, String configString) throws IOException {
        configString += "\n# Void sometimes cancels illegal packets such as with timer, after X packets in a second cancelled, when should\n" +
                "# we simply kick the player? This is required as some packet limiters don't count packets cancelled by void.\n" +
                "packet-spam-threshold: 150\n";
        Files.write(config.toPath(), configString.getBytes());
    }

    private void newOffsetHandlingAntiKB(File config, String configString) throws IOException {
        configString = configString.replaceAll("  # How much of an offset is \"cheating\"\r?\n  # By default this is 1e-5, which is safe and sane\r?\n  # Measured in blocks from the correct movement\r?\n  threshold: 0.001\r?\n  setbackvl: 3",
                "  # How much should we multiply total advantage by when the player is legit\n" +
                        "  setback-decay-multiplier: 0.999\n" +
                        "  # How large of an offset from the player's velocity should we create a violation for?\n" +
                        "  # Measured in blocks from the possible velocity\n" +
                        "  threshold: 0.001\n" +
                        "  # How large of a violation in a tick before the player gets immediately setback?\n" +
                        "  # -1 to disable\n" +
                        "  immediate-setback-threshold: 0.1\n" +
                        "  # How large of an advantage over all ticks before we start to setback?\n" +
                        "  # -1 to disable\n" +
                        "  max-advantage: 1\n" +
                        "  # This is to stop the player from gathering too many violations and never being able to clear them all\n" +
                        "  max-ceiling: 4"
        );
        Files.write(config.toPath(), configString.getBytes());
    }

    @Override
    public String getStringElse(String key, String otherwise) {
        return config.getStringElse(key, otherwise);
    }

    @Override
    public @Nullable String getString(String key) {
        return config.getString(key);
    }

    @Override
    public List<String> getStringList(String key) {
        return config.getStringList(key);
    }

    @Override
    public List<String> getStringListElse(String key, List<String> otherwise) {
        return config.getStringListElse(key, otherwise);
    }

    @Override
    public int getIntElse(String key, int other) {
        return config.getIntElse(key, other);
    }

    @Override
    public long getLongElse(String key, long otherwise) {
        return config.getLongElse(key, otherwise);
    }

    @Override
    public double getDoubleElse(String key, double otherwise) {
        return config.getDoubleElse(key, otherwise);
    }

    @Override
    public boolean getBooleanElse(String key, boolean otherwise) {
        return config.getBooleanElse(key, otherwise);
    }

    @Override
    public <T> T get(String key) {
        return config.get(key);
    }

    @Override
    public <T> @Nullable T getElse(String key, T otherwise) {
        return config.getElse(key, otherwise);
    }

    @Override
    public <K, V> Map<K, V> getMap(String key) {
        return config.getMap(key);
    }

    @Override
    public @Nullable <K, V> Map<K, V> getMapElse(String s, Map<K, V> map) {
        return config.getMapElse(s, map);
    }

    @Override
    public @Nullable <T> List<T> getList(String path) {
        return config.getList(path);
    }

    @Override
    public @Nullable <T> List<T> getListElse(String path, List<T> otherwise) {
        return config.getListElse(path, otherwise);
    }

    @Override
    public boolean hasLoaded() {
        return initialized;
    }

}
