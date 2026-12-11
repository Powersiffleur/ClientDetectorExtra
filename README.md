# 🛡️ ClientDetectorExtra

**ClientDetectorExtra** est un plugin de détection de clients (brands) haute performance, conçu pour les serveurs Minecraft modernes. Il permet d'identifier précisément quel client (Lunar, Forge, Fabric, etc.) tes joueurs utilisent, tout en supportant les joueurs Bedrock via Geyser.

---

## 🚀 Caractéristiques

- **⚡ Performance Extrême :** Système de mise en cache (`msgCache`) pour éviter les lectures de fichiers répétitives.
- **🌌 Compatibilité Folia :** Utilise `foliascheduler` pour une exécution thread-safe sur les serveurs multithreadés.
- **🎨 Full HEX & MiniMessage :** Support complet des couleurs Hexadécimales, des dégradés (gradients) et des styles modernes.
- **📱 Support Geyser/Bedrock :** Détecte automatiquement si un joueur provient de l'édition Bedrock.
- **📢 Notifications & Webhooks :** Alertes configurables en jeu, sur la console et directement dans un salon Discord via Webhook.
- **⛔ Blacklist & Actions Automatiques :** Restriction de clients/mods non autorisés avec sanctions personnalisées (`KICK`, `BAN`, `COMMAND`, `NOTIFY`).
- **📋 Export de Rapport (Dump) :** Génération rapide de rapports de données en ligne via l'API `pastes.dev`.
- **📜 Historique des clients (SQLite) :** Chaque connexion est enregistrée, consultable avec `/cdetect history <joueur>`.
- **🔄 Alerte de changement de client :** Prévient le staff (jeu, console, Discord) quand un joueur change de client entre deux connexions ou en pleine partie.
- **🧩 Détection des mods :** Liste les mods d'un joueur grâce aux canaux enregistrés par son client.
- **🔌 PlaceholderAPI :** Placeholders prêts à l'emploi pour tes scoreboards, TAB, etc.
- **🌍 Multi-langue :** Messages en français et en anglais (`lang/fr.yml`, `lang/en.yml`), entièrement personnalisables.
- **🔔 Mises à jour automatiques :** Vérification toutes les 6h et notification cliquable aux administrateurs.

---

## 🛠️ Spécifications Techniques

| Caractéristique | Détails |
| :--- | :--- |
| **Version Java** | Java 21 |
| **API Minecraft** | Paper / Folia 1.17+ |
| **Forks Supportés** | Paper, Folia, Canvas, Purpur, Pufferfish |
| **Dépendances Shaded** | `foliascheduler`, `fastboard`, `bStats` |
| **Dépendances Optionnelles** | `PlaceholderAPI`, `Floodgate` |

---

## 💻 Utilisation de l'API & Événements

Si vous êtes un développeur, vous pouvez facilement intégrer **ClientDetectorExtra** à votre propre plugin.

### 1. Événement personnalisé (`PlayerClientDetectEvent`)
Déclenché dès que le client d'un joueur est identifié par le serveur :

```java
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import santexfr.events.PlayerClientDetectEvent;

public class MyListener implements Listener {

    @EventHandler
    public void onClientDetect(PlayerClientDetectEvent event) {
        String player = event.getPlayer().getName();
        String brand = event.getClientBrand();
        boolean bedrock = event.isBedrock();

        System.out.println(player + " s'est connecté avec " + brand + " (Bedrock: " + bedrock + ")");
    }
}
```

### 2. Méthodes de l'API
```java
import santexfr.api.ClientDetectorAPI;
import santexfr.ClientDetectorExtra;
import org.bukkit.entity.Player;
import java.util.List;
import java.util.Map;

// Récupérer l'instance de l'API
ClientDetectorAPI api = ClientDetectorExtra.getApi();

// Vérifier si un joueur est sur Bedrock
boolean isBedrock = api.isBedrock(player);

// Récupérer le nom du client (Brand)
String brand = api.getClientBrand(player);

// Récupérer la liste des joueurs utilisant un client spécifique
List<Player> lunarPlayers = api.getPlayersByClientBrand("lunarclient:v1_20");

// Obtenir les statistiques globales de connexion
Map<String, Integer> stats = api.getGlobalStats();
stats.forEach((brandName, count) -> {
    System.out.println("Client: " + brandName + " | Connectés: " + count);
});

// Nettoyer un nom de client complexe
String cleanName = api.getBaseBrand("lunarclient:v1_20_4"); // Retourne "LunarClient"
```

---

## 📜 Commandes & Permissions

| Commande | Description | Permission |
| :--- | :--- | :--- |
| `/cdetect info <joueur>` | Affiche le client et le statut Bedrock d'un joueur | `clientdetector.admin` |
| `/cdetect list <client>` | Liste les joueurs connectés utilisant un client (`bedrock` supporté) | `clientdetector.admin` |
| `/cdetect mods <joueur>` | Affiche les mods détectés d'un joueur | `clientdetector.admin` |
| `/cdetect history <joueur>` | Affiche l'historique des clients d'un joueur | `clientdetector.admin` |
| `/cdetect gui` | Ouvre le menu interactif répertoriant les clients actifs | `clientdetector.admin` |
| `/cdetect stats` | Affiche la répartition en % des clients sur le serveur | `clientdetector.admin` |
| `/cdetect dump` | Génère un rapport `pastes.dev` des statistiques actuelles | `clientdetector.admin` |
| `/cdetect reload` | Recharge `config.yml` et les fichiers de langue | `clientdetector.admin` |

### Permissions spéciales :
- `clientdetector.admin` : Donnée par défaut pour toutes les commandes d'administration.
- `clientdetector.bypass.blacklist` : Permet à un joueur de contourner les sanctions de la blacklist.

> 💡 La permission admin est configurable via l'option `permission` du `config.yml`.

---

## 🔌 Placeholders (PlaceholderAPI)

| Placeholder | Description |
| :--- | :--- |
| `%clientdetector_brand%` | Client du joueur |
| `%clientdetector_bedrock%` | Oui / Non selon si le joueur est sur Bedrock |
| `%clientdetector_mods%` | Liste des mods détectés |
| `%clientdetector_mods_count%` | Nombre de mods détectés |
| `%clientdetector_count_<client>%` | Nombre de joueurs connectés avec ce client (ex : `%clientdetector_count_fabric%`) |
| `%clientdetector_clients_count%` | Nombre de clients différents connectés |

---

## 🛠️ Compilation

Pour compiler le projet vous-même :
1. Clonez le dépôt.
2. Assurez-vous d'avoir **Maven** et **Java 21** installés.
3. Exécutez la commande suivante :
```bash
mvn clean package
```

---

## 📂 Configuration (`config.yml`)

Les messages se trouvent dans `lang/fr.yml` et `lang/en.yml` (choisis avec `language`). Ils utilisent le format **MiniMessage** : balises comme `<gradient:#55ffff:#5555ff>`, codes HEX `<#FFFFFF>`, liens cliquables, etc.

```yaml
check-for-update: true
notify-console: true
notify-admin: true
permission: "clientdetector.admin"

# Langue des messages : fr ou en (fichiers dans plugins/ClientDetectorExtra/lang/)
# Une ancienne section "messages:" ici reste prise en compte et surcharge le fichier de langue.
language: fr

# Historique des clients (SQLite) + alerte quand un joueur change de client entre deux connexions
history:
  enabled: true
  alert-on-change: true
  max-entries-shown: 10

# Détection des mods via les canaux enregistrés par le client
mods:
  enabled: true
  # Espaces de noms ignorés dans /clientdetector mods
  ignored:
    - "minecraft"
    - "bungeecord"
    - "velocity"

webhooks:
  enabled: false # Mets ton URL puis passe à true
  url: "https://discord.com/api/webhooks/..."
  alert-bedrock: true
  all-clients: true # Si true, ignore la liste et alerte pour tout le monde
  alert-brands:
    - "forge"
    - "fabric"
  alert-client-change: true # Alerte Discord quand un joueur change de client

blacklist:
  enabled: true
  # Mots-clés déclencheurs (insensible à la casse)
  restricted-brands:
    - "meteor"
    - "wurst"
    - "cheat"
  # Actions déclenchées si un mot-clé correspond.
  # Types disponibles : KICK, BAN, COMMAND, NOTIFY
  actions:
    - "NOTIFY" # Alerte les administrateurs en jeu
    - "KICK:<red>Les clients modifiés ne sont pas autorisés sur ce serveur !"
    # - "COMMAND:kick %player% Client interdit"
    # - "BAN:Triche (Client Interdit)"
```
