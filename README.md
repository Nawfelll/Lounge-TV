<p align="center"><img src="docs/lounge/lounge.svg" alt="Lounge pour Android TV · 3.0.3" width="100%"></p>

<h1 align="center">Ton cinéma chez toi. Tes amis à une pause près.</h1>

<p align="center"><a href="https://nawflix-duo.awflix--uo.workers.dev/site/">Découvrir Lounge</a>　·　<a href="CHANGELOG-3.0.2.md">Confidentialité sur TV</a>　·　<a href="CHANGELOG-3.0.0.md">Les nouveautés de la V3</a>　·　<a href="https://github.com/Nawfelll/Lounge-Desktop">Version Windows</a></p>

**Nawflix devient Lounge.** Prépare une soirée avec tes amis, retrouve tes films sur grand écran et regarde le même épisode à distance avec Lounge Together. Une application libre et gratuite pour Android TV, développée par Nawfel.

## Installer sur ton téléviseur, ta box ou ton projecteur

**[Télécharger Lounge 3.0.3 pour Android TV · APK ARM](https://github.com/Nawfelll/Lounge-TV/releases/download/v3.0.3/Lounge-3.0.3-Android-TV.apk)** · [Guide et nouveautés](CHANGELOG-3.0.3.md)

**Lounge Server** te permet de lire les vidéos de ton [PC Windows](https://github.com/Nawfelll/Lounge-Desktop/releases/tag/v3.0.3) sur le même réseau local. Ouvre **Paramètres → Lounge Server** sur les deux appareils, puis compare les codes avant de valider l’association sur le PC.

1. Place l’APK sur ton appareil Android TV, puis ouvre-le depuis le gestionnaire de fichiers.
2. Confirme l’installation sur le téléviseur. Pour une mise à jour depuis Nawflix 2.2.1, conserve l’application existante.
3. Lance Lounge. Utilise la télécommande pour ouvrir le salon depuis l’accueil et suis les instructions de connexion à l’écran.

L’APK vise les appareils ARM 32 et 64 bits. Le téléviseur doit exécuter Android TV ou Google TV. Les testeurs de l’alpha séparée peuvent voir deux icônes car le paquet public reprend celui de la version 2.2.1.

## Au bout de la télécommande

**Pour toi** · Les films terminés et les séries suivies sur cet appareil et dans la sauvegarde PC du profil guident les recommandations. Les extensions de la TV déterminent les titres proposés.

**Accueil** · Retrouve ta bibliothèque, les sagas et tes lectures en cours. Le mode allégé réduit les effets sur les appareils plus modestes.

**Lounge** · Le raccourci remplace Découvrir. Ouvre les cartes des amis, retrouve les fauteuils du groupe et sélectionne une date pour votre prochaine séance.

**Playlists** · Ajoute des titres sur ton PC et laisse ton profil retrouver la liste sur la télé. Tu peux reprendre les épisodes dans l’ordre ou laisser le hasard composer le programme.

## Une soirée avec Lounge Together

1. **Choisissez un film.** Proposez vos titres dans le salon. À deux, Moka peut trancher. À partir de trois membres, votez pour les propositions des autres.
2. **Donnez-vous rendez-vous.** Choisissez une date dans Soirée et invitez des amis ou le groupe.
3. **Ouvrez une salle.** Une personne lance Lounge Together et communique le code aux autres. Chacun ouvre sa propre copie du même titre. Privilégiez la même édition.
4. **Lancez la séance.** La lecture, les pauses et la position se synchronisent entre Windows et Android TV.

Lounge ne fournit aucun film ni aucune série. Utilise tes fichiers, ton serveur multimédia ou des extensions compatibles auxquels tu as légalement accès. La salle ne transmet pas la vidéo aux autres participants.

## Ton profil

Le compte Google donne accès à Lounge. Dans Profil, choisis ton portrait, ton identifiant et tes coups de cœur. Passe par Confidentialité pour décider qui voit ta présence, le titre en cours, ton historique et tes notes. La migration depuis un ancien compte Nuvio se fait dans l’application Windows.

## Compiler pour Android TV

Le projet utilise Kotlin, Jetpack Compose, TV Material 3 et le SDK Android. Avec un JDK 21, copie `local.example.properties` dans `local.properties` puis renseigne la configuration requise pour tes services. Garde les identifiants privés et la clé de signature hors du dépôt.

```powershell
.\gradlew.bat :app:assembleFullDebug
```

Pour une distribution, configure ta signature de production et utilise `:app:assembleFullRelease`. Les mises à jour d’une installation existante exigent le même identifiant et le même certificat.

## Licence et crédits

Lounge est distribué sous la [GNU GPL v3.0](LICENSE), comme Nuvio TV. Le code source modifié de chaque version distribuée est disponible sous le tag correspondant à son APK. Consultez également **À propos → Licences et attributions** pour les crédits des bibliothèques et services utilisés.

Nuvio TV : [NuvioMedia/NuvioTV](https://github.com/NuvioMedia/NuvioTV). Merci aux auteurs et contributeurs du projet d'origine.

Sons de navigation : kit « sine » de [SND](https://snd.dev) (Dentsu), utilisé selon ses conditions d'utilisation. Ces sons ne sont pas couverts par la GPL et ne peuvent pas être redistribués seuls sans retouche.

Son d’intro historique : « Movie trailer epic impact » de [Mixkit](https://mixkit.co), sous la Mixkit Sound Effects Free License. Il n'est pas couvert par la GPL et ne peut pas être redistribué seul.
