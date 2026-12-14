package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.permissions.PermissionDefault;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * LuckPerms benzeri basit yetki sistemi.
 * Her oyuncu icin tek bir dinamik yetki dugumu olusturulur; grup + kisisel yetkiler bu dugumun
 * cocuklari olur. Boylece joker ("*") yetkiler bile tek seferde uygulanir.
 */
public final class PermissionManager {

    public static final class Group {
        public final String name;
        public String display;
        public String prefix = "";
        public String suffix = "";
        public String nameColor = "";
        public String icon = "";
        public int weight;
        public boolean isDefault;
        public final List<String> parents = new ArrayList<>();
        public final List<String> permissions = new ArrayList<>();

        Group(String name) {
            this.name = name;
            this.display = name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
        }
    }

    private static final String NODE = "chaoscore.player.";

    private final ChaosCore plugin;
    private final File groupsFile;
    private final File usersFile;
    private final Map<String, Group> groups = new LinkedHashMap<>();
    private final Map<UUID, String> userGroups = new HashMap<>();
    private final Map<UUID, List<String>> userPerms = new HashMap<>();
    private final Map<UUID, String> userNames = new HashMap<>();
    private final Map<UUID, PermissionAttachment> attachments = new HashMap<>();

    public PermissionManager(ChaosCore plugin) {
        this.plugin = plugin;
        this.groupsFile = new File(plugin.getDataFolder(), "groups.yml");
        this.usersFile = new File(plugin.getDataFolder(), "users.yml");
        load();
    }

    // ------------------------------------------------------------------ yukleme / kaydetme

    public void load() {
        groups.clear();
        userGroups.clear();
        userPerms.clear();
        userNames.clear();

        YamlConfiguration y = YamlConfiguration.loadConfiguration(groupsFile);
        ConfigurationSection sec = y.getConfigurationSection("groups");
        if (sec != null) {
            for (String key : sec.getKeys(false)) {
                ConfigurationSection s = sec.getConfigurationSection(key);
                if (s == null) continue;
                Group g = new Group(key.toLowerCase(Locale.ROOT));
                g.display = s.getString("display", g.display);
                g.prefix = s.getString("prefix", "");
                g.suffix = s.getString("suffix", "");
                g.nameColor = s.getString("name-color", "");
                g.icon = s.getString("icon", "");
                g.weight = s.getInt("weight", 0);
                g.isDefault = s.getBoolean("default", false);
                for (String p : s.getStringList("parents")) g.parents.add(p.toLowerCase(Locale.ROOT));
                for (String p : s.getStringList("permissions")) g.permissions.add(p.toLowerCase(Locale.ROOT));
                groups.put(g.name, g);
            }
        }
        if (getDefault() == null) {
            Group def = groups.get("default");
            if (def == null) {
                def = new Group("default");
                def.display = "Oyuncu";
                def.prefix = "&7[Oyuncu]";
                def.weight = 1;
                groups.put("default", def);
            }
            def.isDefault = true;
        }

        YamlConfiguration u = YamlConfiguration.loadConfiguration(usersFile);
        ConfigurationSection us = u.getConfigurationSection("users");
        if (us != null) {
            for (String key : us.getKeys(false)) {
                UUID id;
                try {
                    id = UUID.fromString(key);
                } catch (IllegalArgumentException e) {
                    continue;
                }
                ConfigurationSection s = us.getConfigurationSection(key);
                if (s == null) continue;
                String grp = s.getString("group");
                if (grp != null) userGroups.put(id, grp.toLowerCase(Locale.ROOT));
                userNames.put(id, s.getString("name", key));
                List<String> perms = new ArrayList<>();
                for (String p : s.getStringList("permissions")) perms.add(p.toLowerCase(Locale.ROOT));
                if (!perms.isEmpty()) userPerms.put(id, perms);
            }
        }
    }

    public void saveGroups() {
        YamlConfiguration y = new YamlConfiguration();
        for (Group g : groups.values()) {
            String b = "groups." + g.name + ".";
            y.set(b + "display", g.display);
            y.set(b + "prefix", g.prefix);
            y.set(b + "suffix", g.suffix);
            y.set(b + "name-color", g.nameColor);
            y.set(b + "icon", g.icon);
            y.set(b + "weight", g.weight);
            y.set(b + "default", g.isDefault);
            y.set(b + "parents", g.parents);
            y.set(b + "permissions", g.permissions);
        }
        try {
            y.save(groupsFile);
        } catch (IOException e) {
            plugin.getLogger().severe("groups.yml kaydedilemedi: " + e.getMessage());
        }
    }

    public void saveUsers() {
        YamlConfiguration y = new YamlConfiguration();
        Set<UUID> ids = new HashSet<>(userGroups.keySet());
        ids.addAll(userPerms.keySet());
        for (UUID id : ids) {
            String b = "users." + id + ".";
            y.set(b + "name", userNames.getOrDefault(id, id.toString()));
            if (userGroups.containsKey(id)) y.set(b + "group", userGroups.get(id));
            if (userPerms.containsKey(id)) y.set(b + "permissions", userPerms.get(id));
        }
        try {
            y.save(usersFile);
        } catch (IOException e) {
            plugin.getLogger().severe("users.yml kaydedilemedi: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ grup islemleri

    public Group group(String name) {
        return name == null ? null : groups.get(name.toLowerCase(Locale.ROOT));
    }

    public Collection<Group> groups() {
        return groups.values();
    }

    public Group getDefault() {
        for (Group g : groups.values()) if (g.isDefault) return g;
        return null;
    }

    public Group getGroup(UUID id) {
        Group g = group(userGroups.get(id));
        return g != null ? g : getDefault();
    }

    public Group createGroup(String name, int weight) {
        Group g = new Group(name.toLowerCase(Locale.ROOT));
        g.weight = weight;
        g.parents.add(getDefault().name);
        groups.put(g.name, g);
        return g;
    }

    public boolean deleteGroup(String name) {
        Group g = group(name);
        if (g == null || g.isDefault) return false;
        groups.remove(g.name);
        for (Group o : groups.values()) o.parents.remove(g.name);
        userGroups.values().removeIf(v -> v.equals(g.name));
        saveUsers();
        return true;
    }

    public void setDefault(Group target) {
        for (Group g : groups.values()) g.isDefault = false;
        target.isDefault = true;
    }

    public void setUserGroup(UUID id, String groupName, String lastName) {
        userGroups.put(id, groupName.toLowerCase(Locale.ROOT));
        userNames.put(id, lastName);
        saveUsers();
    }

    public List<String> getUserPerms(UUID id) {
        return userPerms.computeIfAbsent(id, k -> new ArrayList<>());
    }

    public void touchUser(UUID id, String name) {
        userNames.put(id, name);
    }

    /** Rutbe atanmis veya kisisel yetkisi olan bilinen kullanicilar (uuid -> son isim). */
    public Map<UUID, String> knownUsers() {
        Map<UUID, String> out = new LinkedHashMap<>();
        Set<UUID> ids = new LinkedHashSet<>(userGroups.keySet());
        ids.addAll(userPerms.keySet());
        for (UUID id : ids) out.put(id, userNames.getOrDefault(id, id.toString()));
        return out;
    }

    /** Cevrimdisi oyuncu icin yetki sorgusu (bakim modu, yetkili listesi vb.). */
    public boolean has(UUID id, String perm) {
        Map<String, Boolean> eff = effective(getGroup(id));
        for (String p : userPerms.getOrDefault(id, List.of())) put(eff, p);
        perm = perm.toLowerCase(Locale.ROOT);
        Boolean exact = eff.get(perm);
        if (exact != null) return exact;
        boolean result = false;
        for (Map.Entry<String, Boolean> e : eff.entrySet()) {
            String k = e.getKey();
            if (k.equals("*") || (k.endsWith(".*") && perm.startsWith(k.substring(0, k.length() - 1)))) {
                result = e.getValue();
            }
        }
        return result;
    }

    // ------------------------------------------------------------------ yetki hesaplama

    /** Grup + ebeveynlerin yetkileri (ebeveyn once, cocuk sonra). */
    public Map<String, Boolean> effective(Group g) {
        Map<String, Boolean> res = new LinkedHashMap<>();
        collect(g, res, new HashSet<>());
        return res;
    }

    private void collect(Group g, Map<String, Boolean> res, Set<String> seen) {
        if (g == null || !seen.add(g.name)) return;
        for (String parent : g.parents) collect(groups.get(parent), res, seen);
        for (String perm : g.permissions) put(res, perm);
    }

    private static void put(Map<String, Boolean> map, String perm) {
        boolean value = !perm.startsWith("-");
        String key = value ? perm : perm.substring(1);
        map.remove(key);
        map.put(key, value);
    }

    private Map<String, Boolean> expand(Map<String, Boolean> eff) {
        Map<String, Boolean> out = new LinkedHashMap<>();
        for (Map.Entry<String, Boolean> e : eff.entrySet()) {
            String k = e.getKey();
            boolean v = e.getValue();
            if (k.equals("*")) {
                for (Permission reg : Bukkit.getPluginManager().getPermissions()) {
                    if (!reg.getName().startsWith(NODE)) out.put(reg.getName(), v);
                }
            } else if (k.endsWith(".*")) {
                String pre = k.substring(0, k.length() - 1);
                for (Permission reg : Bukkit.getPluginManager().getPermissions()) {
                    if (reg.getName().startsWith(pre) && !reg.getName().startsWith(NODE)) out.put(reg.getName(), v);
                }
                out.put(k, v);
            } else {
                out.put(k, v);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ oyuncuya uygulama

    public void apply(Player p) {
        unload(p);
        UUID id = p.getUniqueId();
        Map<String, Boolean> eff = effective(getGroup(id));
        for (String perm : userPerms.getOrDefault(id, List.of())) put(eff, perm);

        String node = NODE + id;
        Permission dynamic = new Permission(node, PermissionDefault.FALSE, expand(eff));
        Bukkit.getPluginManager().addPermission(dynamic);

        PermissionAttachment att = p.addAttachment(plugin);
        att.setPermission(node, true);
        attachments.put(id, att);
        p.updateCommands();
    }

    public void unload(Player p) {
        PermissionAttachment old = attachments.remove(p.getUniqueId());
        if (old != null) {
            try {
                p.removeAttachment(old);
            } catch (IllegalArgumentException ignored) {
                // zaten kaldirilmis
            }
        }
        Bukkit.getPluginManager().removePermission(NODE + p.getUniqueId());
    }

    public void applyAll() {
        for (Player p : Bukkit.getOnlinePlayers()) apply(p);
    }
}
