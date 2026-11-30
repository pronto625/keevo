# Parité Keevo en ligne (V1 2.0.1) → Bref du jour (app RN) — 28/11/2026

## Ce qui a été comparé

- **Keevo en ligne** : l'app Flutter V1 2.0.1 de la branche `release/2.0.x` (`keevo/app/lib`), soit 65 écrans et 21 dossiers de fonctions.
- **Bref du jour** : le dépôt `AI/bref`, au commit `00daac2` de la branche `fix/e2e-corrections-2026-11-23`.
  - Ce commit contient la dernière branche poussée par le dev mobile, `br-migrate-api-to-keevo` `a52667e` du 23/11. Le dev mobile n'a rien poussé depuis.
  - L'app compte 101 routes.
- **Backend** : refonte `681bfc29`, en local sur la base `keevo_e2e`, avec WhatsApp, push, SMS, e-mail et paiement coupés.

## Méthode

1. **Inventaire statique, fonction par fonction**, en 4 lots : lot A (compte et administration), lot B (caisse, ventes, accueil, contacts), lot C (catalogue, stock, inventaire, audit), lot D (rapports, rentabilité, exports, synchro et hors ligne).
   - Chaque bouton, filtre, option et règle de la V1 a été cherché dans le code RN, avec un verdict : CONFORME, PARTIEL, DIFFÉRENT, ABSENT ou CASSÉ.
   - Les détails sont dans `lot-*.md`.
2. **Vérification sur l'émulateur** des écarts majeurs encore jamais testés.
   - Les tests du 23/11 portaient tous sur une entreprise neuve. Cette fois, j'ai reproduit une **entreprise V1 migrée** :
     - facturation désactivée par le propriétaire, comme le fait la migration V50 ;
     - un employé avec téléphone + mot de passe et sans identifiant, comme le laisse la migration V41.
   - Les captures sont dans `screens/`.

## Bloquants confirmés sur l'appareil

| # | Constat | Preuve |
|---|---|---|
| 1 | **Les ventes d'une entreprise V1 sont invisibles.** Une vente en caisse arrive bien au serveur (35ᵉ vente en base), mais n'apparaît ni dans l'onglet Ventes ni dans le chiffre d'affaires de l'accueil. L'app ne lit les ventes qu'à travers les factures automatiques, et la facturation est désactivée pour toutes les entreprises V1 (V50). L'historique V1 n'est jamais lu (`/sales/history` n'est pas appelé). | `emu-v1-04`, `emu-v1-05` |
| 2 | **Un employé V1 ne peut pas se connecter.** « Je suis un commercial » envoie le numéro comme identifiant, d'où « Identifiant ou mot de passe incorrect ». L'API accepte pourtant `phoneNumber` + mot de passe : vérifié par curl. | `emu-v1-15`, `emu-v1-16` |
| 3 | **La fiche d'un employé V1 ne s'enregistre pas** : « L'identifiant est requis ». Si le propriétaire saisit un identifiant, l'app l'affiche comme enregistré alors que le serveur ne l'a jamais reçu : la colonne `username` reste vide et une connexion avec cet identifiant est refusée. Le téléphone de l'employé n'est affiché nulle part. | `emu-v1-08` à `emu-v1-11` |
| 4 | **Toucher une notification n'ouvre rien.** Elle est seulement marquée lue, y compris pour un transfert à réceptionner. Le `deepLink` envoyé par le serveur est ignoré. Les textes du serveur affichent « XAF ». | `emu-v1-12`, `emu-v1-13` |
| 5 | **Un produit archivé ne peut plus être restauré.** La base contient 1 archivé sur 10 produits, l'app en affiche 9, sans filtre « Archivés » ni bouton de désarchivage. | — |

## Bloquants trouvés dans le code (non rejoués, preuves dans les lots)

- **Le vendeur (employé V1) perd** le catalogue en lecture, le stock de sa boutique, l'inventaire, la réception des transferts, la clôture de journée et le rapport du jour. Il n'a ni onglet Produits ni onglet Modules (lots A, B et C).
- **Annulation d'une vente limitée au jour même** ; la V1 permettait d'annuler toute vente terminée (lot B).
- **Brouillons de produits** : ils ont disparu, et les brouillons V1 s'affichent comme des produits actifs (lot C).
- **Suppression du compte** : elle ne peut pas être annulée depuis l'app (déconnexion immédiate, fenêtre de récupération jamais affichée). Pas d'acceptation des CGU à l'inscription (lot A).
- **File hors ligne non durable** : expiration à 24 h, une dizaine d'écritures sans reprise, aucun écran « Opérations bloquées ». Une vente refusée à la synchro disparaît (lot D).

## Écarts gênants (résumé, détail dans les lots)

- **Caisse** :
  - pas de monnaie à rendre ;
  - pas de remise en % ;
  - pas de prix de ligne négocié ;
  - pas de quantité au clavier ;
  - pas de filtre par catégorie ;
  - pas de correction d'article ;
  - pas de « Vider » ;
  - pas de période « Cette semaine » ;
  - pas d'aperçu avant la clôture ;
  - la référence Mobile Money n'apparaît pas dans la fiche de la vente.
- **Catalogue et stock** :
  - pas de gestion des catégories ;
  - SKU non modifiable ;
  - pas d'écran « Mouvements de stock » ;
  - historique d'un produit réduit aux 10 derniers mouvements ;
  - pas de vue de disponibilité multi-boutiques ;
  - transferts sans filtres ;
  - import sans association des colonnes.
- **Pilotage** :
  - pas d'historique des rapports envoyés ;
  - pas de classement des vendeurs ;
  - rentabilité sans détail par produit ;
  - exports sans relance ni CSV hors ligne ;
  - accueil sans comparaison avec hier, sans graphe et sans stock bas ;
  - journal d'audit en anglais technique, sans filtres ni détail.
- **Compte** :
  - pas de changement volontaire de mot de passe ;
  - pas de mot de passe oublié pour un membre ;
  - jeton push conservé après la déconnexion ;
  - pas de bandeaux compte suspendu, essai expiré ou 7 jours sans synchro ;
  - entrepôts non gérés ;
  - pas d'activité par employé ;
  - « Actif depuis » et « Dernière connexion » affichent la date du jour.
- **Clients et fournisseurs** :
  - pas d'archivage ;
  - modification d'un client en ligne seulement ;
  - téléphone non modifiable ;
  - les anciens clients sans boutique sont rattachés à la première boutique.
- **Offre** : en V1, un propriétaire au plan gratuit avait les rapports, les exports CSV et les alertes. Dans l'app RN, ces fonctions sont réservées aux plans payants (point à trancher par le produit, voir P07).

## Ce qui est déjà conforme ou meilleur

- **Connexion** : démarrage hors ligne et choix de l'entreprise.
- **Caisse** : vente en espèces ou mobile money, annulation du jour (avec avoir), ventes hors ligne envoyées une seule fois.
- **Catalogue** : tri, filtre « Non suivi », prix conseillé, code-barres, fusion de produits, page Stock « À racheter ».
- **Inventaire** : complet ou partiel, avec rapport d'écarts.
- **Transferts** : réception.
- **Factures et devis** : bien plus riches qu'en V1.
- **Nouveautés** : dépenses, résultat du mois, WhatsApp, IA, MCP.
- **API** : toutes les routes appelées par l'app pour le catalogue et le stock existent au backend.

## Suite donnée

Les écarts ont été corrigés en 5 stories, dans `_bmad-output/planning-artifacts/parite-keevo-v1-bref/`, sur la branche `feat/parite-keevo-v1` du dépôt AI/bref :
- P01 : thème Keevo ;
- P02 : comptes et connexion ;
- P03 : ventes sans facturation ;
- P04 : tout le reste de la parité, soit les anciennes P04 à P10, réunies à la demande du propriétaire du produit ;
- P05 : les 30 défauts de la campagne téléphone.

## Verdict final (29/11/2026)

**Ce qui a été vérifié :**
- **Campagne sur le téléphone (Redmi d'abord), le 29/11 de 02:25 à 05:45** :
  - app `bda95e7` ;
  - toutes les fonctions V1 des lots A à D et les 17 scénarios de P04 ;
  - trois rôles : propriétaire, vendeur et employé V1 ;
  - en ligne, hors ligne et hors ligne avec relance de l'app ;
  - deux appareils et plusieurs boutiques.
  - **Résultat** : 9 OK sur 25 scénarios complets et 30 défauts (K01–K30), dont 2 bloquants : une vente perdue pendant une suspension et le classement invisible chez le vendeur. Le détail est dans `videos/CAMPAGNE.md`.
- **Corrections (P05)** :
  - app `0992002`, 442 tests automatiques ;
  - API, de `1944f416` à `9524efd6`, en ajouts seulement, compatible avec la V1 2.0.1 ;
  - revue en 5 couches puis revue des corrections, sans rien de reporté.
- **Rejeu sur le Redmi et l'émulateur** (index `videos/P05.md`) :
  - **30 défauts sur 30 réglés** ; K21 est une limite du banc d'essai : l'émulateur n'enregistre pas de jeton push, alors que le Redmi en reçoit un ;
  - non-régression : 5 sur 5 ;
  - 3 sur 3 pour les points que la campagne n'avait pas pu jouer : compte désactivé, connexion du propriétaire, et C9.4/C9.5 ;
  - 9 défauts trouvés pendant le rejeu, tous corrigés puis rejoués.

**Verdict.** Chaque fonction V1 des lots A à D existe dans l'app Bref et fonctionne sur le téléphone, avec les données d'une entreprise V1 migrée :
- la facturation est désactivée ;
- un employé se connecte avec son téléphone, sans identifiant.

**Ce qui n'a pas pu être joué, et pourquoi :**
- **Toucher d'une notification push reçue.** L'émulateur n'a pas de jeton, et le volet du Redmi contient des notifications personnelles. L'ouverture de l'écran visé depuis la liste des notifications de l'app est bien jouée.
- **Choix entre plusieurs entreprises.** Aucun compte de test n'appartient à deux entreprises.
- **Connexion Google ou Apple, photo de produit, recherche avec accents** (adb ne tape pas d'accents) **et message WhatsApp entrant.**
- **Relance d'un export en arrière-plan.** Il faut plus de 5 000 lignes.
- **Envois réels** de SMS, WhatsApp, e-mails et paiements. Ils attendent des numéros de test et l'accord du propriétaire du produit.

**Décisions qui reviennent au propriétaire du produit :**
- fonctions payantes pour les comptes V1 au plan gratuit ;
- couleurs de Bref plus foncées en mode clair ;
- format de référence `KEV-XXXXXX` imposé, alors que la V1 acceptait une référence libre ;
- rattrapage des jours non clôturés par la clôture automatique.

## P09 — Cloisonnement par rôle (30/11/2026)

**Demande.** Chacun ne voit et ne fait que ce que son rôle permet, à l'écran et dans l'API.

**Corrigé.**
- **API** (`2b59da7d`, revue `59734afc`, ajouts seulement, compatible V1 2.0.1) :
  - fournisseurs : création, modification et archivage réservés au propriétaire et au gérant, par l'API comme par la synchro ; la lecture ne change pas ;
  - `/sync/devices` : un membre ne voit plus que ses propres appareils.
- **App** (`6a1c2da`, revue `0c081cb` et `3b26e74`, versionCode 13) :
  - chaque droit d'un rôle personnalisé ouvre exactement son écran, limité à la boutique du membre : Dépenses (voir, saisir, supprimer), Résultat, annulation d'une vente du jour, ventes de toute la boutique, équipe de sa boutique, prix d'achat ;
  - les droits sont relus au retour au premier plan, au retour du réseau, après un refus du serveur et à l'ouverture d'un écran réservé. Une copie gardée d'une session précédente ne peut que retirer des droits ;
  - 37 écrans réservés affichent « Accès réservé » quand on les ouvre par un lien direct sans le droit.

**Vérifié.**
- **Matrice API rejouable** (`roles-matrix/`) : 65 lignes KO avant ; **358/358 OK** après, rejouée après la revue. Elle couvre l'employée simple, un rôle personnalisé par droit, le rôle combiné, la gérante et le propriétaire.
- **Redmi** (captures `screens/P09/`, index `P09.md`) :
  - a, employée simple : ses modules V1 seulement, pas d'annulation, 18 liens directs refusés ;
  - b, rôle ajouté pendant que l'app est ouverte : visible au retour au premier plan, sans attendre 10 minutes ;
  - c, rôle retiré : tout disparaît, les ventes des collègues aussi (18 → 14) ;
  - d, propriétaire : rien ne change ;
  - après la revue : modification de boutique refusée, dépense ouverte avec une autre boutique dans le lien enregistrée dans Akwa, fiche de la gérante refusée au délégué.
- **Tests** : 566 tests de l'app (547 avant P09), tsc et lint au même niveau qu'avant ; tests du backend verts, paquet par paquet.
- **Revue** en 5 couches : 44 constats, dont 9 moyens et 9 bas corrigés. Le Redmi a montré un défaut de plus, corrigé : un formulaire vide pour un membre que le délégué ne gère pas. Rien n'est reporté.

**Verdict.** Le cloisonnement est tenu des deux côtés. L'API refuse tout ce qui sort du rôle ou de la boutique, et l'app n'affiche plus d'écran ni de bouton que le serveur refuserait.

**Points pour le propriétaire du produit.**
- Un employé peut toujours créer, modifier et archiver un produit, et changer un prix dans sa boutique, comme en V1. Le propriétaire est prévenu. C'est à décider.
- La gestion des fournisseurs suit le rôle (propriétaire et gérant), pas un droit qu'on peut attribuer : le serveur n'a pas de droit « fournisseurs ».
- Le gérant ne voit plus que ses propres appareils dans `/sync/devices`. Les appareils de son équipe restent visibles depuis la fiche de chaque membre.

## P10 — Logo en filigrane des documents (30/11/2026)

**Demande.** Le logo de l'entreprise, en grand et très pâle (environ 8 %), au centre des factures, devis et avoirs A4,
derrière le contenu. C'est une option du propriétaire, coupée par défaut.

**Fait.**
- **API** (`068c57b7`, ajouts seulement, compatible V1 2.0.1) :
  - `GET/PUT /api/v1/invoicing/settings/documents` renvoie maintenant `logoWatermark`. Dans un PUT, un champ absent ne change rien et `null` remet la valeur à faux. Seul le propriétaire peut la changer : un autre membre reçoit un 403 avec un message en français. Migration `V21` du module de facturation.
  - Le moteur PDF ne gère pas l'opacité. Le logo est donc pâli une fois (alpha × 0,08, 1200 px au plus), puis gardé en cache par son contenu. Il est posé centré sur chaque page, derrière le contenu, sur les modèles Keevo, Classique, Moderne et Minimal et sur l'avoir. Il ne va jamais sur un ticket.
  - Le lien public et l'envoi servent le même PDF. Sans logo, ou avec un logo illisible, le PDF ne change pas.
- **App** (`088c31a`, `11683c0`, versionCode 14) :
  - Paramètres › Documents (propriétaire, facturation active) : un interrupteur et un aperçu en miniature. Sans logo, l'interrupteur est grisé et un bandeau mène à « Profil de l'entreprise ».
  - « Profil de l'entreprise » a maintenant un bloc Logo : choisir, remplacer, retirer.
  - Les modèles A4 imprimés ou partagés par l'app reçoivent le même filigrane. Les tickets ne le reçoivent jamais.

**Vérifié.**
- **Tests backend** : rendu de chaque modèle A4 et de l'avoir avec et sans l'option, sans logo, avec un logo illisible et sur tous les tickets. Le filigrane apparaît une fois par page et les textes restent identiques. Aussi testés : le pâlissement, le cache, la règle du propriétaire et l'API complète. Les tests sont lancés paquet par paquet.
- **Tests app** : 572 (566 avant), tsc 42 et lint 5, comme avant.
- **PDF de l'API** et **Redmi** : voir `screens/P10/P10.md`. Les données de test ont été remises en place.
- **Suivi P09 c-03** : la relance hors ligne n'applique que les droits par défaut (OK). Un défaut a été trouvé puis corrigé : au retour du réseau, la tuile « Dépenses » ne revenait qu'au redémarrage (`screens/P09/P09.md`).

**Points pour le propriétaire du produit.**
- Sur le modèle Moderne, les cartes blanches (tableau, références) cachent le filigrane, qui reste visible sur le fond gris.
- Le logo de test a été déposé par l'API et non par le sélecteur de photos du Redmi, pour ne pas ouvrir la galerie personnelle.
- Les entreprises sans le module Facturation (toutes les entreprises venues de V1) ne voient pas l'option : leurs PDF ne changent pas.

**Revue (5 couches, 43 constats).** Aucun constat haut ; 6 moyens et 7 bas corrigés (backend `739e5561`, `3ed1c35b` ; app `3145cbc`) :
- le cache du logo pâli est borné en taille (8 Mo) et se remplit une seule fois par logo ; le logo est pâli à 600 px au plus ;
- l'app relit le réglage et le logo toutes les 5 minutes (un logo changé ailleurs n'est plus imprimé pendant une heure) ;
- le journal dit « logo en filigrane : oui » ou « non » ;
- tests ajoutés : avoir téléchargé par l'API, filigrane visible sur Moderne (rendu en pixels), rôle personnalisé avec la gestion des factures (refusé), ticket comparé sans l'option, colonne V21, garde « A4 seulement » de l'app ;
- trouvé en relisant les PDF : le mode de paiement s'imprimait en code (« mobile_money ») ; il s'imprime maintenant en français (« Mobile Money », « Espèces »…).
Rien n'est reporté. Tests : app 573/573, tsc 42, lint 5 ; backend vert paquet par paquet.
