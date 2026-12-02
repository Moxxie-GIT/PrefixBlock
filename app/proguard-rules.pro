# Règles R8 propres à PrefixBlock.
#
# Aucune règle n'est nécessaire aujourd'hui : Room, Hilt, kotlinx-serialization (routes typées de
# Navigation, format d'export JSON), DataStore et Compose fournissent leurs propres règles.
# libphonenumber lit ses métadonnées par chemin absolu (getResourceAsStream), indépendant du
# renommage des classes.
#
# Les noms des énumérations (RuleList, RuleType, Sensitivity) sont stockés dans la base Room, le
# fichier d'export JSON et DataStore. Ils restent stables : `Enum.name` est une constante écrite
# à la compilation, que R8 ne renomme pas.
#
# Vérifié sur le Galaxy S26 Ultra avec la version release (voir CLAUDE.md §9, phase 6).
