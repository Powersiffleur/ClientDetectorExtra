# 🛡️ ClientDetectorExtra

🇬🇧 [English](README.md) | 🇫🇷 **Français**

**ClientDetectorExtra** est un mod serveur Fabric qui indique la marque déclarée par chaque client, par exemple Vanilla, Fabric, Forge ou Lunar Client. Il liste les espaces de noms annoncés par les canaux du client, conserve l’historique des connexions dans SQLite et peut reconnaître les joueurs Bedrock via Geyser ou Floodgate.

Il s’agit du port Fabric 26.3 de ClientDetectorExtra 1.1.1. [Projet d’origine de SantexFR](https://github.com/SanTexFR/ClientDetectorExtra)

---

## 🚀 Fonctionnalités

- **⚡ Écritures SQLite en arrière-plan** — Enregistre l’historique et les compteurs d’utilisation hors du thread principal.
- **🎨 Couleurs HEX et MiniMessage** — Couleurs hexadécimales, dégradés, liens cliquables et texte au survol.
- **🌍 Français et anglais** — Les messages sont personnalisables dans `lang/fr.yml` et `lang/en.yml`.
- **📱 Geyser et Floodgate** — Reconnaît les joueurs Bedrock lorsque l’API correspondante est disponible.
- **🧩 Détection par les canaux** — Liste les espaces de noms annoncés par chaque client. La liste dépend des canaux que le client enregistre.
- **📜 Historique SQLite** — Enregistre les connexions lorsque l’historique est activé. Les admins peuvent le consulter pour un joueur hors ligne.
- **🔄 Alertes de changement de client** — Détecte les changements pendant une session et entre deux connexions. Les alertes entre deux connexions utilisent l’historique SQLite.
- **📢 Notifications et Discord** — Alertes configurables en jeu, dans la console et via un webhook Discord.
- **⛔ Liste noire de clients** — Recherche des mots-clés dans la marque du client et exécute les actions `KICK`, `BAN`, `COMMAND` ou `NOTIFY`.
- **🖱️ Menu d’administration** — Parcours les clients en ligne, téléporte-toi vers un joueur, expulse-le ou copie son UUID.
- **📋 Statistiques et rapports** — Affiche la répartition des clients en ligne, sauvegarde un rapport texte et peut générer un lien Pastes.dev.
- **📊 Utilisation du mod** — Consulte les compteurs locaux persistants et, avec FastStats, suis l’utilisation sur plusieurs serveurs.
- **🔌 Text Placeholder API** — Affiche les informations du client dans les scoreboards, listes de joueurs et hologrammes compatibles sur Fabric.
- **🔔 Vérificateur de mises à jour** — Consulte le dépôt GitHub configuré toutes les six heures et peut afficher aux admins un lien cliquable vers la version disponible.

---

## 🛠️ Installation

Place le JAR dans le dossier `mods/` du serveur et remplace l’ancien JAR de ClientDetectorExtra s’il est déjà installé. Les joueurs gardent leur client Java habituel. Pour une migration depuis Paper ou Folia, arrête les deux serveurs et copie `config.yml`, `lang/` et le fichier SQLite `history.db` depuis `plugins/ClientDetectorExtra/` vers `config/clientdetectorextra/`. Garde les mêmes UUID de joueurs pour relier leurs anciennes et nouvelles connexions.

| Élément | Détails |
| --- | --- |
| Minecraft | Java Edition 26.3 |
| Java | 25 ou ultérieur |
| Serveur | Fabric Loader 0.20.1 ou ultérieur |
| Dépendance requise | Fabric API 0.166.2+26.3 ou une version ultérieure pour Minecraft 26.3 |
| Intégrations facultatives | Geyser / Floodgate, Text Placeholder API 3.2.0+26.3 |
| Stockage | SQLite dans `config/clientdetectorextra/history.db` |
| Dépendances intégrées | SQLite JDBC, Fabric Permissions API, Adventure MiniMessage, SnakeYAML et FastStats |

---

## 💻 API et événements

Enregistre un callback Fabric pour recevoir le joueur, sa marque et son statut Bedrock quand le mod identifie la marque ou détecte un changement pendant la session.

```java
import net.fabricmc.api.ModInitializer;
import santexfr.ClientDetectorExtra;
import santexfr.api.ClientDetectorAPI;
import santexfr.events.PlayerClientDetectEvent;

public final class ClientObserver implements ModInitializer {

    @Override
    public void onInitialize() {
        PlayerClientDetectEvent.EVENT.register((player, brand, bedrock) -> {
            ClientDetectorAPI api = ClientDetectorExtra.getApi();
            String name = player.getGameProfile().name();
            System.out.printf("%s utilise %s (Bedrock = %s)%n", name, brand, bedrock);
            System.out.println(String.join(", ", api.getMods(player)));
        });
    }
}
```

Depuis le thread serveur, `ClientDetectorExtra.getApi()` donne accès à `isBedrock(player)`, `getClientBrand(player)`, `getBaseBrand(brand)`, `getMods(player)`, `getPlayersByClientBrand(brand)`, `getActiveClientBrands()` et `getGlobalStats()`. L’API utilise le type Minecraft `ServerPlayer` pour les joueurs.

---

## 📜 Commandes et permissions

Utilise `/clientdetector` ou son alias `/cdetect`.

| Commande | Description |
| --- | --- |
| `/cdetect info <joueur>`, `/cdetect check <joueur>` | Affiche la marque et le statut Bedrock d’un joueur en ligne |
| `/cdetect list <client>` | Liste les joueurs en ligne dont la marque correspond à la recherche. Accepte aussi `bedrock` |
| `/cdetect mods <joueur>` | Affiche les espaces de noms annoncés par le client d’un joueur en ligne |
| `/cdetect history <joueur>` | Affiche les connexions enregistrées, même si le joueur est hors ligne |
| `/cdetect gui`, `/cdetect menu` | Ouvre le menu d’administration |
| `/cdetect stats` | Affiche la répartition des clients en ligne |
| `/cdetect usage` | Affiche les démarrages, les connexions cumulées et le pic de joueurs simultanés |
| `/cdetect dump` | Sauvegarde un rapport dans `config/clientdetectorextra/dumps/` et l’envoie à Pastes.dev si l’option est activée |
| `/cdetect reload` | Recharge la configuration et les fichiers de langue |

La permission d’administration par défaut est `clientdetector.admin`. Elle se règle avec `permission` dans la configuration. Les opérateurs de niveau 2 ou supérieur ont accès par défaut. La permission `clientdetector.bypass.blacklist` exempte un joueur de la liste noire.

---

## 🔌 Placeholders

Installe Text Placeholder API pour Fabric pour utiliser ces placeholders dans les mods compatibles. [Text Placeholder API](https://github.com/Patbox/TextPlaceholderAPI)

| Placeholder | Description |
| --- | --- |
| `%clientdetector:brand%` | Marque déclarée par le client du joueur |
| `%clientdetector:bedrock%` | Indique si le joueur est sur Bedrock |
| `%clientdetector:mods%` | Liste des espaces de noms annoncés par le client |
| `%clientdetector:mods_count%` | Nombre d’espaces de noms annoncés après filtrage |
| `%clientdetector:count fabric%` | Nombre de joueurs dont la marque contient l’argument, ici `fabric` |
| `%clientdetector:clients_count%` | Nombre de marques de clients différentes en ligne |

---

## 🛠️ Compilation

Avec un JDK 25, exécute `./gradlew build` sur macOS ou Linux, ou `gradlew.bat build` sous Windows. Le JAR installable se trouve dans `build/libs/clientdetectorextra-fabric-1.1.1+fabric.26.3.jar`.

---

## 📂 Configuration

Modifie `config/clientdetectorextra/config.yml`. Choisis `fr` ou `en` avec `language`. Les fichiers MiniMessage se trouvent dans `config/clientdetectorextra/lang/`. Les réglages d’une ancienne section `messages:` ont priorité sur le fichier de langue.

```yaml
check-for-update: true
notify-console: true
notify-admin: true
permission: "clientdetector.admin"
language: fr

history:
  enabled: true
  alert-on-change: true
  max-entries-shown: 10

mods:
  enabled: true
  ignored: ["minecraft", "bungeecord", "velocity"]

webhooks:
  enabled: false
  url: ""
  alert-bedrock: true
  all-clients: true
  alert-brands: ["forge", "fabric"]
  alert-client-change: true

blacklist:
  enabled: true
  restricted-brands: ["meteor", "wurst", "cheat"]
  actions:
    - "NOTIFY"
    - "KICK:<red>Les clients modifiés ne sont pas autorisés sur ce serveur !"

dump:
  upload-to-pastes: true

updates:
  repository: "SanTexFR/ClientDetectorExtra"

faststats:
  enabled: false
  project-token: ""
```

---

## 📊 Statistiques d’utilisation

`/cdetect usage` affiche les totaux depuis l’installation de la version 1.1.1. Les compteurs persistent après redémarrage et fonctionnent avec `history.enabled: false`.

**FastStats** permet de suivre le nombre de serveurs, de joueurs en ligne et les versions utilisées dans un tableau de bord. L’envoi des statistiques est facultatif et désactivé par défaut. Une fois l’accès obtenu, crée un projet FastStats, règle `faststats.enabled: true`, ajoute le jeton dans `faststats.project-token` et redémarre le serveur. Tu peux aussi fournir le jeton via `CLIENTDETECTOREXTRA_FASTSTATS_TOKEN`, qui prend la priorité. Si FastStats crée `config/faststats/config.properties` à ce démarrage, l’envoi commence au redémarrage suivant. Règle `enabled=false` dans ce fichier pour désactiver FastStats globalement. [Accès à FastStats](https://faststats.dev/mods) · [Données collectées](https://faststats.dev/info)
