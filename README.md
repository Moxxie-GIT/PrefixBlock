# PrefixBlock

Application Android qui **rejette les appels indésirables avant que le téléphone ne sonne**,
en particulier les appels « Wangiri » (une sonnerie depuis un indicatif exotique, puis plus
personne), **sans gêner les appels légitimes de numéros inconnus**.

- Fonctionne hors ligne : aucune donnée ne quitte le téléphone, pas de publicité, pas de télémétrie.
- Aucune permission sensible : ni contacts, ni SMS, ni journal d'appels.
- En cas d'erreur ou de lenteur, l'appel sonne normalement (*fail-open*).

## Fonctionnement

PrefixBlock utilise le service officiel d'Android pour filtrer les appels (`CallScreeningService`).
Il doit être désigné comme **application d'identification de l'appelant et de spam** : bouton
« Configurer » de l'accueil, ou Paramètres Android > Applications > Applications par défaut.

Chaque appel entrant d'un numéro **hors contacts** est comparé aux règles. Android ne soumet
jamais les contacts à PrefixBlock.

| Ordre | Règle | Effet |
|---|---|---|
| 1 | Numéro complet en liste blanche | toujours autorisé |
| 2 | Numéro complet en liste noire | bloqué |
| 3 | Règles marquées « prioritaires » | appliquées avant les suivantes |
| 4 | Préfixes | le plus précis l'emporte ; à égalité, l'autorisation l'emporte |
| 5 | Expressions régulières | une autorisation l'emporte sur un blocage |
| 6 | Aucune règle | autorisé |

Exemple : avec `+1` autorisé et `+1876` bloqué, un appel de Jamaïque (+1 876) est rejeté et un
appel de New York (+1 212) sonne.

**Règles par défaut**
- Bloqués : +870 (Inmarsat), +674 (Nauru), +960 (Maldives), +685 (Samoa), +683 (Niue).
- Autorisés : +33 (France), +590 (Guadeloupe, Saint-Barthélemy, Saint-Martin), +1 (Amérique du
  Nord et Caraïbes).

Ces numéros sont bloqués de base car la majorité des spams arrivant aux numéros dans les antilles sont ceux la.

Les numéros masqués sont toujours autorisés. Samsung propose déjà leur blocage.

## Écrans

- **Accueil** : état de la protection, appels bloqués (jour, semaine, mois), derniers appels
  rejetés, alertes de détection.
- **Règles** : listes noire et blanche, numéro complet, préfixe ou expression régulière, règles
  prioritaires. L'éditeur vérifie la saisie et indique les pays couverts par un préfixe.
- **Historique** : appels rejetés, recherche, filtre par période. Un appel peut être autorisé
  directement (numéro ou indicatif).
- **Détection** : repère les appels répétés, les numéros qui se suivent et les rafales d'appels
  d'une même origine étrangère.
  - Elle observe les appels inconnus qui ont sonné : numéro et date, gardés 7 jours en local.
  - Elle **ne bloque jamais seule** : chaque alerte propose une règle, que l'on valide ou non.
- **Paramètres** : rôle de filtrage, export/import des règles (JSON), couleurs du fond d'écran.

## Limites connues (Android)

- **Journal d'appels** : Android inscrit toujours un appel rejeté comme « bloqué » dans le journal,
  même quand l'application demande le contraire. Seules les applications d'opérateur y échappent.
- **Après un redémarrage** : avant le premier déverrouillage, les règles sont inaccessibles
  (stockage chiffré). Les appels sonnent alors normalement.
- **Appels courts** : leur durée n'est pas connue sans lire le journal d'appels, ce que PrefixBlock
  ne fait pas.

## Compiler

Prérequis : Android Studio 2026.1.1 ou plus récent (JDK 21 fourni), SDK Android 37.
Téléphone sous Android 10 minimum.

```bash
./gradlew test               # tests JVM (moteur de règles et application)
./gradlew assembleDebug      # version de test « PrefixBlock (test) », installable à côté de la version finale
./gradlew assembleRelease    # version finale optimisée (R8) : app/build/outputs/apk/release/
```

La version finale est signée si `~/.gradle/gradle.properties` (hors du dépôt) contient :

```properties
prefixblock.signing.storeFile=C:/chemin/vers/prefixblock-release.jks
prefixblock.signing.storePassword=…
prefixblock.signing.keyAlias=prefixblock
prefixblock.signing.keyPassword=…
```

Sans ces propriétés, l'APK de release est produit non signé.

## Structure

- `core/rules/` : module Kotlin pur, sans dépendance Android. Il contient la normalisation des
  numéros (libphonenumber), la validation, le moteur de priorité, la détection et le format
  d'export.
- `app/` : interface Jetpack Compose (Material 3), base Room, réglages DataStore, injection Hilt
  et service de filtrage.

Les consignes de développement détaillées sont dans [CLAUDE.md](CLAUDE.md).
