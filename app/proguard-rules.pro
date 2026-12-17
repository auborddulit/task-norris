# Règles R8 propres à Task Norris. Les bibliothèques AndroidX fournissent les leurs.

# dnsjava (recherche du serveur CalDAV par DNS) cite JNA, JNDI, Lombok et une
# liaison SLF4J qui n'existent que sur un ordinateur ; sur Android il s'en passe.
-dontwarn com.sun.jna.**
-dontwarn javax.naming.**
-dontwarn lombok.Generated
-dontwarn org.slf4j.impl.StaticLoggerBinder
