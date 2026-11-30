# Tutoriels vidéo — Bref Point pour les utilisateurs de Keevo V1

Ces tutoriels montrent, en vidéo et en étapes, les actions clés de la nouvelle app **Bref Point** à un propriétaire, un gérant ou un vendeur qui vient de **Keevo V1**.

- Tournage : 30/11/2026, émulateur Android, app `feat/parite-keevo-v1` `5ddec4d` (versionCode 10), thème **Keevo clair**, langue **français**, touchers visibles. Clips 08, 09, 33 et 34 refaits le même jour après les correctifs D1 à D4 (app `0fdd480`, versionCode 11).
- Données de démonstration : entreprise « Alimentation Mbarga » (propriétaire Jean-Pierre Mbarga, vendeuse Awa Ngono, Boutique Akwa).
- Les vidéos (`NN-<action>.mp4`) sont à côté de ce fichier. Elles ne sont pas versionnées dans git : demandez-les à l'équipe si le dossier n'en contient pas.
- Rôles : **P** = propriétaire, **G** = gérant, **V** = vendeur. Un rôle personnalisé peut ajouter ou retirer des droits (voir 08).

## Vous venez de Keevo

La barre du bas de Bref compte cinq onglets : **Accueil**, **Ventes**, **Caisse** (bouton rond au centre), **Produits**, **Modules**. Votre profil s'ouvre en touchant votre avatar en haut à gauche de l'accueil.

| Écran de Keevo V1 | Où il est dans Bref |
|---|---|
| Connexion (propriétaire par code, employé par téléphone + mot de passe) | Écran « Qui êtes-vous ? » : **Je suis propriétaire** ou **Je suis un commercial** |
| Mot de passe oublié / réinitialisation | **Je suis un commercial** › **Mot de passe oublié ?** |
| Mot de passe temporaire à changer, changer mon mot de passe | Profil › **Changer mon mot de passe** |
| Choix de l'entreprise | Proposé après la connexion si vous en avez plusieurs (rôle affiché, plus de code « kv_… ») |
| Tableau de bord (propriétaire / employé) | Onglet **Accueil** (indicateurs, 7 derniers jours, top produits, vos boutiques) |
| Tableau d'une boutique | Modules › **Boutiques** › **Voir les ventes** (écran « Détails boutique ») |
| Caisse, panier, remise, encaissement, ticket | Onglet **Caisse** (bouton rond) puis **Encaisser** |
| Produit inconnu à la caisse (brouillon) | Caisse › recherche › **Créer « … »** ; validation : Produits › bandeau « produits en brouillon à valider » |
| Historique des ventes, détail d'une vente | Onglet **Ventes** (filtres en haut à droite, recherche) |
| Ventes en attente | Onglet **Ventes** › filtres › Statut **À valider** |
| Résumé du jour / clôture (onglet « Jour ») | Modules › **Clôture de journée** (aussi bouton **Clôturer la journée** sur l'accueil du vendeur) |
| Catalogue (actifs, archivés, rupture, stock bas, brouillons) | Onglet **Produits** (pastilles Tous, Brouillons, Stock bas, Rupture, Sans suivi, Archivés) |
| Catégories | Produits › **Catégories** (ou Modules › Catégories) |
| Import CSV | Produits › **Importer** |
| Fiche produit, entrée de stock, ajustement, seuil | Produits › un produit (boutons **Entrée de stock**, **Ajuster**, champ « Seuil d'alerte ») |
| Historique du stock d'un produit | Fiche produit › **DERNIERS MOUVEMENTS** › **Voir tout** |
| Vue globale du stock, disponibilité entre boutiques | Modules › **Stock** (pastille **À racheter**) |
| Mouvements de stock | Modules › **Mouvements de stock** |
| Inventaire, comptage, rapport d'écarts | Modules › **Inventaires** |
| Transferts | Modules › **Transferts** |
| Clients / fournisseurs | Modules › **Clients** / **Fournisseurs** |
| Équipe, création / modification d'un employé | Modules › **Équipe** |
| Rôles personnalisés (nouveau) | Modules › **Rôles et permissions** |
| Boutiques | Modules › **Boutiques** |
| Rapports du propriétaire | Éclatés : Modules › **Rapports**, **Rentabilité**, **Classement**, **Clôture de journée** |
| Historique des rapports, détail d'un rapport | Modules › Clôture de journée › **Historique des rapports** (ou Rapports avancés) |
| Préférences des rapports, alertes | Modules › **Rapports avancés** et **Alertes** |
| Rentabilité produits / performances boutiques | Modules › **Rentabilité** (bascule **Produits** / **Boutiques**) |
| Classement des vendeurs | Modules › **Classement** |
| Export, export hors ligne, Mes exports | Modules › **Exports** (l'écran passe tout seul en export « depuis le téléphone » hors connexion) |
| Journal d'audit (historique des actions) | Modules › **Journal d'audit** |
| Notifications | Cloche en haut à droite de l'accueil |
| Réglages, compte | Profil, et Profil › **Paramètres** (thème, langue, Mes modules, sécurité, suppression du compte) |
| Abonnement, limites du forfait | Profil › **Plan …** |
| Opérations bloquées, conflits, réglages de synchro | Profil › **Opérations bloquées**, **Conflits de synchronisation**, **Historique des synchronisations** |
| Appareils | Profil › **Appareils connectés** |
| Aide, avis | Profil › **Aide et tutoriels**, **Noter l'application** |

## Sommaire

- Compte : [01](#01--connexion-du-propriétaire-par-code) · [02](#02--connexion-dun-employé) · [03](#03--changer-son-mot-de-passe-ou-le-retrouver) · [04](#04--choisir-le-thème) · [05](#05--changer-la-langue)
- Boutiques et équipe : [06](#06--créer-une-boutique-règle-de-lentrepôt) · [07](#07--fiche-dune-boutique) · [08](#08--créer-un-rôle-personnalisé) · [09](#09--ajouter-un-employé-et-choisir-son-rôle) · [10](#10--mes-modules)
- Catalogue : [11](#11--créer-un-produit) · [12](#12--catégories) · [13](#13--archiver-et-restaurer-un-produit) · [14](#14--produit-créé-à-la-caisse-par-un-vendeur) · [15](#15--valider-un-produit-provisoire) · [16](#16--importer-des-produits-csv)
- Stock : [17](#17--entrée-de-stock) · [18](#18--ajuster-le-stock) · [19](#19--mouvements-de-stock) · [20](#20--inventaire-complet-ou-partiel-et-rapport-décarts) · [21](#21--transfert-entre-boutiques) · [22](#22--réception-dun-transfert-par-le-vendeur) · [23](#23--à-racheter)
- Ventes : [24](#24--vente-en-espèces-avec-monnaie-rendue) · [25](#25--vente-payée-par-mobile-money) · [26](#26--remise-en-pourcentage) · [27](#27--prix-négocié-sur-une-ligne) · [28](#28--quantité-au-clavier) · [29](#29--vente-hors-connexion-puis-synchronisation) · [30](#30--historique-des-ventes-et-détail) · [31](#31--annuler-une-vente) · [32](#32--clôture-de-journée) · [33](#33--opérations-bloquées)
- Clients et fournisseurs : [34](#34--clients) · [35](#35--fournisseurs)
- Pilotage : [36](#36--accueil) · [37](#37--rapports-et-historique-des-rapports) · [38](#38--préférences-des-rapports-et-partage-du-classement) · [39](#39--classement-des-vendeurs) · [40](#40--rentabilité) · [41](#41--export-csv-en-ligne-et-hors-ligne) · [42](#42--journal-daudit-qui-a-fait-quoi) · [43](#43--notifications) · [44](#44--abonnement) · [45](#45--appareils-connectés) · [46](#46--supprimer-le-compte-puis-annuler)
- [Défauts vus pendant les tutoriels](#défauts-vus-pendant-les-tutoriels)

---

## Compte

### 01 — Connexion du propriétaire par code
Qui : **P** · Vidéo : [01-connexion-proprietaire.mp4](01-connexion-proprietaire.mp4) (0:40)

1. Sur « Qui êtes-vous ? », touchez **Je suis propriétaire**.
2. Choisissez l'onglet **Téléphone** (ou **Email**), saisissez votre numéro et touchez **Continuer**.
3. Saisissez le code à 6 chiffres reçu par SMS ou WhatsApp, puis touchez **Vérifier**.

Astuces : plus de mot de passe pour le propriétaire, seulement un code. **Continuer avec Google** marche aussi si votre compte y est lié. Si vous avez plusieurs entreprises, l'app vous demande laquelle ouvrir.

### 02 — Connexion d'un employé
Qui : **G**, **V** · Vidéo : [02-connexion-employe.mp4](02-connexion-employe.mp4) (0:29)

1. Sur « Qui êtes-vous ? », touchez **Je suis un commercial**.
2. Dans **Téléphone ou identifiant**, saisissez le numéro (ou l'identifiant, s'il en a un).
3. Saisissez le **Mot de passe** (l'œil l'affiche), puis touchez **Se connecter**.

Astuces : les comptes employés repris de Keevo V1 se connectent avec leur numéro et leur mot de passe V1 ; un identifiant n'est pas obligatoire. Le vendeur arrive sur « Mes ventes du jour » de sa boutique.

### 03 — Changer son mot de passe ou le retrouver
Qui : **G**, **V** (le propriétaire n'a pas de mot de passe) · Vidéo : [03-mot-de-passe-change-ou-oublie.mp4](03-mot-de-passe-change-ou-oublie.mp4) (2:06)

Changer :
1. Profil › **Changer mon mot de passe**.
2. Remplissez **Mot de passe actuel**, **Nouveau mot de passe**, **Confirmer le nouveau mot de passe**, puis **Confirmer**.

Mot de passe oublié :
1. Écran de connexion **Je suis un commercial** › **Mot de passe oublié ?**
2. Saisissez le **Numéro de téléphone**, touchez **Recevoir le code**.
3. Saisissez le **Code reçu (6 chiffres)**, le nouveau mot de passe deux fois, puis **Changer le mot de passe**. Reconnectez-vous.

Astuces : 8 caractères au moins, dont un chiffre. Sans numéro sur le compte, demandez au propriétaire : Équipe › le membre › réinitialiser le mot de passe.

### 04 — Choisir le thème
Qui : **P**, **G**, **V** · Vidéo : [04-changer-le-theme.mp4](04-changer-le-theme.mp4) (0:58)

1. Profil › **Paramètres**.
2. Sous **Thème**, touchez **Bref** (jaune) ou **Keevo** (bleu, les couleurs de V1).
3. Sous **Affichage**, choisissez **Clair**, **Sombre** ou **Système**.

Astuce : le choix est gardé sur le téléphone ; chaque employé choisit le sien.

### 05 — Changer la langue
Qui : **P**, **G**, **V** · Vidéo : [05-changer-la-langue.mp4](05-changer-la-langue.mp4) (0:42)

1. Profil › **Paramètres** › **Langue**.
2. Touchez **Français** ou **English**. Toute l'app change aussitôt.

## Boutiques et équipe

### 06 — Créer une boutique (règle de l'entrepôt)
Qui : **P** · Vidéo : [06-creer-une-boutique.mp4](06-creer-une-boutique.mp4) (1:59)

1. Modules › **Boutiques** › **Nouvelle boutique**.
2. Type : **Boutique**. (**Entrepôt** est grisé quand l'entreprise en a déjà un : « Vous avez déjà un entrepôt (Magasin Logbaba). Une entreprise n'a qu'un seul entrepôt. »)
3. Remplissez **Nom de la boutique**, **Adresse (facultatif)**, **Téléphone**, **Description**, puis touchez **Nouvelle boutique** en bas.
4. Retrouvez-la avec **Rechercher une boutique...**

Astuces : un seul entrepôt par entreprise, et il ne vend pas. Le nombre de boutiques dépend du forfait (voir 44).

### 07 — Fiche d'une boutique
Qui : **P** · Vidéo : [07-fiche-d-une-boutique.mp4](07-fiche-d-une-boutique.mp4) (1:04)

1. Modules › **Boutiques** › **Voir les ventes** sur la carte de la boutique.
2. Lisez le chiffre du jour et d'hier, la tendance, le nombre d'employés, le graphique **Jour / Semaine / Mois / Année**.
3. Plus bas : **Rapports de la boutique**, **Ventes de la boutique (filtrer par employé)**, produits à racheter, plus vendus, ventes récentes.

### 08 — Créer un rôle personnalisé
Qui : **P** · Vidéo : [08-creer-un-role-personnalise.mp4](08-creer-un-role-personnalise.mp4) (1:08)

1. Modules › **Rôles et permissions** › **Nouveau rôle**.
2. **Nom du rôle** (ex. « Caissier principal »).
3. **Basé sur** : **Gérant**, **Employé** (proposé) ou **Lecteur**. Les droits du rôle de base sont cochés d'emblée ; retoucher le rôle déjà choisi ne change rien.
4. **Boutiques** : cochez celles où le rôle s'applique (aucune = toutes).
5. **Droits** : **Créer des ventes** est déjà coché (droit de base d'Employé) ; cochez les droits en plus (ex. **Annuler une vente du jour**, **Voir les prix d'achat**), puis **Enregistrer**.

Astuce : les rôles de base restent **Gérant**, **Employé** et **Lecteur** (lecture seule) ; leur nombre de droits ne compte que les modules actifs de l'entreprise (ici, Facturation coupée : Gérant 7, Employé 1, Lecteur 1). Un droit d'un module coupé n'est jamais coché ni envoyé.

### 09 — Ajouter un employé et choisir son rôle
Qui : **P** (et **G** pour sa boutique) · Vidéo : [09-ajouter-un-employe.mp4](09-ajouter-un-employe.mp4) (2:08)

1. Modules › **Équipe** › **Ajouter un membre**.
2. **Prénom**, **Nom**, **Téléphone**, **Identifiant** (facultatif), **Mot de passe temporaire**.
3. **Boutique assignée** : ouvrez le menu et choisissez la boutique.
4. **Rôle** : **Gérant**, **Vendeur** ou **Lecteur** ; **Rôle personnalisé** : **Aucun** ou un rôle créé en 08.
5. Touchez **Ajouter**. Le membre apparaît avec « Mot de passe non changé » jusqu'à sa première connexion.
6. Sur sa fiche, la carte **Rôle personnalisé** montre son rôle (ex. « Caissier principal ») ; touchez-la pour en choisir un autre ou **Aucun**.

Astuces : vous choisissez vous-même le mot de passe de départ ; l'employé le change à sa première connexion. La fiche du membre montre sa dernière activité et ses ventes du jour.

### 10 — Mes modules
Qui : **P** · Vidéo : [10-mes-modules.mp4](10-mes-modules.mp4) (0:54)

1. Profil › **Paramètres** › **Mes modules**.
2. Coupez un module de votre forfait avec son interrupteur (confirmez **Couper**) ; réactivez-le de la même façon.

Astuce : un module coupé disparaît des menus de toute l'équipe, sans perte de données.

## Catalogue

### 11 — Créer un produit
Qui : **P**, **G** · Vidéo : [11-creer-un-produit.mp4](11-creer-un-produit.mp4) (1:52)

1. Onglet **Produits** › bouton **+** (« Nouveau produit »).
2. **Nom** (ex. « Riz 25 kg »), **Prix de vente (FCFA)**, **Catégorie**.
3. **Prix d'achat (FCFA)** et **Coût de transport (FCFA)** : l'app affiche le coût total, la marge et un prix conseillé (**Appliquer**).
4. **Référence ou code-barres** : scannez ou tapez le code-barres. **Référence** : texte libre (ex. « RIZ25-PARFUME ») ; vide, elle est créée toute seule.
5. **Quantité en stock** et **Boutique du stock de départ**, puis **Enregistrer**.

Astuces : décochez **Suivre le stock** pour un service. Une référence déjà prise est refusée.

### 12 — Catégories
Qui : **P**, **G** · Vidéo : [12-categories.mp4](12-categories.mp4) (1:06)

1. Produits › **Catégories**.
2. **Nouvelle catégorie** › **Ajouter la catégorie**.
3. **Renommer** ou **Désactiver** une catégorie ; une catégorie désactivée se **Réactiver** dans « DÉSACTIVÉES ».

### 13 — Archiver et restaurer un produit
Qui : **P**, **G** · Vidéo : [13-archiver-et-restaurer-un-produit.mp4](13-archiver-et-restaurer-un-produit.mp4) (1:10)

1. Ouvrez le produit, menu **⋮** en haut à droite › **Archiver**, puis confirmez **Archiver**.
2. Pour le retrouver : pastille **Archivés** de la liste Produits › le produit › **⋮** › **Restaurer**.

Astuce : un produit archivé n'est plus proposé à la caisse, son historique reste.

### 14 — Produit créé à la caisse par un vendeur
Qui : **V** (et tous) · Vidéo : [14-produit-cree-en-caisse-par-un-vendeur.mp4](14-produit-cree-en-caisse-par-un-vendeur.mp4) (1:20)

1. **Caisse** › **Rechercher un produit** : tapez le nom d'un produit absent.
2. Touchez **Créer « … »** : fenêtre « Nouveau produit provisoire ».
3. **Prix de vente (FCFA)**, **Quantité en stock**, catégorie, puis **Ajouter à la vente**.
4. **Encaisser** comme d'habitude : l'écran de fin indique « Vente envoyée au propriétaire pour validation ».

### 15 — Valider un produit provisoire
Qui : **P** · Vidéo : [15-valider-un-produit-provisoire.mp4](15-valider-un-produit-provisoire.mp4) (1:21)

1. Onglet **Produits** › bandeau « … produits en brouillon à valider » (pastille **Brouillons**).
2. Ouvrez le produit › **Valider ce produit**.
3. Ajoutez du stock si besoin (**Stock à ajouter (facultatif)**, **Boutique qui reçoit le stock**), puis **Valider**.

Astuce : la vente faite avec ce produit passe d'elle-même de « À valider » à « Payée ». Les autres ventes en attente restent dans Ventes › filtres › **À valider**.

### 16 — Importer des produits (CSV)
Qui : **P** · Vidéo : [16-importer-des-produits-csv.mp4](16-importer-des-produits-csv.mp4) (0:36)

1. Produits › **Importer**.
2. **Télécharger le modèle** si besoin. Colonnes obligatoires : `nom`, `prix_vente` ; facultatives : `prix_achat`, `cout_transport`, `categorie`, `quantite_initiale`, `seuil_min`, `suivi_stock`.
3. **Choisir un fichier CSV** : l'aperçu donne les produits prêts et les lignes à corriger (ex. « Ligne 5 : prix de vente manquant ou illisible »).
4. Touchez **Importer N produit(s)**. Les lignes en erreur ne sont pas importées.

## Stock

### 17 — Entrée de stock
Qui : **P**, **G** · Vidéo : [17-entree-de-stock.mp4](17-entree-de-stock.mp4) (0:54)

1. Ouvrez le produit › **Entrée de stock**.
2. **Quantité reçue**, **Note** (ex. « Livraison du grossiste »), puis **Enregistrer**.

### 18 — Ajuster le stock
Qui : **P**, **G** · Vidéo : [18-ajuster-le-stock.mp4](18-ajuster-le-stock.mp4) (0:54)

1. Ouvrez le produit › **Ajuster**.
2. **Nouvelle quantité** (la quantité réelle), **Note** obligatoire (le motif), puis **Enregistrer**.

### 19 — Mouvements de stock
Qui : **P** · Vidéo : [19-mouvements-de-stock.mp4](19-mouvements-de-stock.mp4) (0:58)

1. Modules › **Mouvements de stock**.
2. Filtrez par type (**Entrée de stock**, **Vente**, **Vente annulée**, **Ajustement**, transfert…), par période (**Aujourd'hui**, **7 jours**, **30 jours**, **Période…**) et par boutique.

Astuce : chaque ligne dit qui, où, quand, la note et « Stock : avant → après ».

### 20 — Inventaire complet ou partiel, et rapport d'écarts
Qui : **P**, **G** · Vidéo : [20-inventaire-et-rapport-d-ecarts.mp4](20-inventaire-et-rapport-d-ecarts.mp4) (1:31)

1. Modules › **Inventaires**, choisissez la boutique › **Démarrer un inventaire**.
2. **Inventaire complet** (tous les produits) ou **Inventaire partiel** (cochez des catégories), puis **Démarrer**.
3. Touchez chaque produit, saisissez la quantité comptée (**−** / **+** ou clavier), **Enregistrer**.
4. **Valider**, puis confirmez **Valider** : le stock est ajusté aux quantités comptées.
5. Le **Rapport d'écarts** s'ouvre : écart net, valeur manquante / en surplus, manques, surplus, conformes ; touchez une ligne pour son détail.

Astuces : **Produit inconnu** ajoute un article trouvé en rayon. **Annuler l'inventaire** abandonne les comptages.

### 21 — Transfert entre boutiques
Qui : **P**, **G** · Vidéo : [21-transfert-entre-boutiques.mp4](21-transfert-entre-boutiques.mp4) (1:33)

1. Modules › **Transferts** › **Nouveau transfert**.
2. **Depuis la boutique**, **Vers la boutique**, **Produit** (recherche), **Quantité (max …)**, **Note (facultatif)**.
3. **Envoyer** : le stock quitte la boutique source, le transfert est « En transit ».

### 22 — Réception d'un transfert par le vendeur
Qui : **V**, **G** de la boutique qui reçoit · Vidéo : [22-reception-d-un-transfert-par-le-vendeur.mp4](22-reception-d-un-transfert-par-le-vendeur.mp4) (0:39)

1. Modules › **Transferts** › pastille **En transit**.
2. **Réceptionner** sur le transfert, puis confirmez **Réceptionner** : la quantité entre dans le stock de la boutique.

### 23 — À racheter
Qui : **P**, **G** · Vidéo : [23-a-racheter.mp4](23-a-racheter.mp4) (0:44)

1. Modules › **Stock**.
2. Pastille **À racheter** : produits en rupture ou sous le seuil, avec la boutique concernée.
3. Choisissez une boutique en haut pour ne voir que la sienne.

Astuce : le seuil se règle sur la fiche produit (« Seuil d'alerte ») ; sans seuil, le seuil par défaut est 5.

## Ventes

### 24 — Vente en espèces avec monnaie rendue
Qui : **P**, **G**, **V** · Vidéo : [24-vente-especes-avec-monnaie.mp4](24-vente-especes-avec-monnaie.mp4) (1:23)

1. **Caisse** : choisissez la boutique (pastilles du haut), touchez les produits (un toucher = +1).
2. Touchez la barre « N article(s) · … — **Encaisser** ».
3. **Espèces**, **Montant reçu** : l'app affiche « Monnaie à rendre ».
4. **CLIENT** › **Choisir** pour rattacher un client (facultatif).
5. **Valider · …** puis **Terminer** (ou **Nouvelle vente**).

### 25 — Vente payée par Mobile Money
Qui : **P**, **G**, **V** · Vidéo : [25-vente-mobile-money.mp4](25-vente-mobile-money.mp4) (1:01)

1. Caisse › produits › **Encaisser**.
2. **Mobile Money**, puis **Référence de la transaction (facultatif)** (ex. « MP251130A21 »).
3. **Valider** puis **Terminer**.

### 26 — Remise en pourcentage
Qui : **P**, **G**, **V** (selon les droits) · Vidéo : [26-remise-en-pourcentage.mp4](26-remise-en-pourcentage.mp4) (1:12)

1. Dans **Encaisser**, à **Remise**, choisissez **%** (ou **FCFA** pour un montant).
2. Tapez le taux : sous-total, remise et total s'affichent. **Supprimer la réduction** l'enlève.
3. Choisissez le paiement et **Valider**.

### 27 — Prix négocié sur une ligne
Qui : **P**, **G**, **V** · Vidéo : [27-prix-negocie-sur-une-ligne.mp4](27-prix-negocie-sur-une-ligne.mp4) (1:06)

1. Dans **Encaisser**, touchez la ligne du produit (crayon).
2. Changez le **Prix unitaire** (le prix du catalogue reste rappelé), puis **Enregistrer**.
3. La ligne porte la mention **modifié** ; le ticket et le détail de la vente montrent le prix barré.

### 28 — Quantité au clavier
Qui : **P**, **G**, **V** · Vidéo : [28-quantite-au-clavier.mp4](28-quantite-au-clavier.mp4) (1:10)

1. Dans **Encaisser**, touchez la ligne.
2. Tapez la **Quantité** (ex. 12) au lieu d'appuyer 12 fois sur **+**, puis **Enregistrer**.

Astuce : **Retirer du panier** enlève la ligne ; **Vider** vide tout le panier.

### 29 — Vente hors connexion, puis synchronisation
Qui : **P**, **G**, **V** · Vidéo : [29-vente-hors-connexion-puis-synchro.mp4](29-vente-hors-connexion-puis-synchro.mp4) (1:52)

1. Sans réseau, le bandeau « Vous êtes hors connexion » s'affiche ; la caisse marche comme d'habitude.
2. Encaissez : le bandeau devient « 1 action(s) en attente de sync » ; dans **Ventes**, la vente est « En attente d'envoi ».
3. Dès que le réseau revient, l'envoi est automatique ; tirez la liste vers le bas pour actualiser.

Astuces : n'effacez pas les données de l'app tant qu'il reste des actions en attente. Profil › **Historique des synchronisations** montre ce qui est parti.

### 30 — Historique des ventes et détail
Qui : **P**, **G** (toute la boutique) ; **V** (ses ventes) · Vidéo : [30-historique-des-ventes-et-detail.mp4](30-historique-des-ventes-et-detail.mp4) (1:07)

1. Onglet **Ventes** : le total en haut exclut les ventes annulées ou à valider.
2. Bouton de filtres : **BOUTIQUE**, **COMMERCIAL**, **TRIER**, période (**Aujourd'hui**, **Cette semaine**, **Personnaliser**…), **STATUT** (**Payées**, **À valider**, **Annulées**), puis **Appliquer** ; **Réinitialiser** remet tout.
3. **Rechercher une vente...** (client, montant…), puis touchez une vente : paiement, mode, client, articles, total.

### 31 — Annuler une vente
Qui : **P**, **G** ; **V** avec le droit « Annuler une vente du jour » · Vidéo : [31-annuler-une-vente.mp4](31-annuler-une-vente.mp4) (0:56)

1. Ouvrez la vente, menu **⋮** › **Annuler la vente**.
2. **Motif de l'annulation** (ex. « Erreur de prix »), puis **Confirmer l'annulation**.
3. La vente affiche « Vente annulée le … » et le motif ; le stock est remis en place.

Astuce : une vente d'un jour précédent ne s'annule qu'en ligne, par le propriétaire. Le même menu propose **Partager le PDF**, **Imprimer** et **Corriger les quantités**.

### 32 — Clôture de journée
Qui : **P**, **G**, **V** · Vidéo : [32-cloture-de-journee.mp4](32-cloture-de-journee.mp4) (0:53)

1. Modules › **Clôture de journée** (le vendeur a aussi **Clôturer la journée** sur son accueil).
2. Choisissez la boutique et le jour : **Aperçu de la journée** (total, espèces, Mobile Money, produits les plus vendus).
3. **Confirmer la clôture** › **Clôturer la journée** : le bilan est figé (« Clôturée à … »).

Astuce : une journée non clôturée l'est automatiquement le soir ; une notification le signale.

### 33 — Opérations bloquées
Qui : **P** (supprimer, rattacher) ; tous (voir, réessayer) · Vidéo : [33-operations-bloquees.mp4](33-operations-bloquees.mp4) (1:10)

1. Le bandeau rouge « 1 opération bloquée » de l'accueil, ou Profil › **Opérations bloquées (N)**.
2. Chaque carte dit le contenu (ex. « Nouveau produit — Riz parfume 25 kg »), la date et le **Motif** du refus.
3. Corrigez la cause puis **Réessayer** ; sinon **Supprimer** › **Exporter d'abord** (copie texte) ou **Continuer sans exporter** › **Supprimer définitivement** (boutons l'un sous l'autre, en entier).
4. Une vente refusée parce que sa boutique ou un produit n'existe plus propose **Rattacher** : choisissez une autre boutique ou un autre produit, puis **Rattacher et renvoyer** : « Opération rattachée et renvoyée. »

## Clients et fournisseurs

### 34 — Clients
Qui : **P**, **G**, **V** (archiver : **P**) · Vidéo : [34-clients.mp4](34-clients.mp4) (2:19)

1. Modules › **Clients** › **Ajouter** (+).
2. **Particulier** ou **Entreprise**, **Nom du client**, **Téléphone**, **Email**, **Date de naissance**, **Adresse**, **Note interne**, puis **Ajouter le client**.
3. Modifier : fiche du client › **⋮** › **Modifier** › **Enregistrer**.
4. Archiver : **⋮** › **Archiver** › **Archiver**. Retrouver : **Afficher les archivés** › **Restaurer**.

Astuce : la fiche montre le total dépensé et l'historique d'achats ; l'accord pour les offres WhatsApp s'y règle.

### 35 — Fournisseurs
Qui : **P**, **G** · Vidéo : [35-fournisseurs.mp4](35-fournisseurs.mp4) (2:59)

1. Modules › **Fournisseurs** › **Nouveau fournisseur**.
2. **Nom du fournisseur**, **Téléphone**, **E-mail**, **Produits fournis** (cochez, puis **Valider**), puis **Enregistrer**.
3. Modifier : fiche › **⋮** › **Modifier**.
4. **Archiver** en bas de la fiche ; pastille **Archivés** › fiche › **Restaurer**.

Astuce : **Appeler**, **WhatsApp**, **E-mail** contactent le fournisseur en un toucher.

## Pilotage

### 36 — Accueil
Qui : **P** (toutes les boutiques) ; **V** (« Mes ventes du jour ») · Vidéo : [36-accueil.mp4](36-accueil.mp4) (1:04)

1. Période : **Tout**, **Aujourd'hui**, **Cette semaine**, **Ce mois**, **Cette année**.
2. Chiffre d'affaires et encaissé, ventes, clients, aujourd'hui contre hier, ventes du mois et panier moyen, 7 derniers jours, produits à racheter, vos boutiques.
3. Le menu **Toutes les boutiques** restreint l'accueil à une boutique.

### 37 — Rapports et historique des rapports
Qui : **P** ; **V** (« Mes rapports ») · Vidéo : [37-rapports-et-historique.mp4](37-rapports-et-historique.mp4) (1:41)

1. Modules › **Rapports** : **Jour**, **Mois**, **Année** ; touchez une ligne pour le rapport détaillé (encaissé, ventes, panier, dépenses, paiements, produits, boutiques).
2. **Historique des rapports** (depuis Clôture de journée ou Rapports avancés) : **Tous / Journalier / Hebdo**, boutique, employé ; touchez un rapport pour son texte complet.

### 38 — Préférences des rapports et partage du classement
Qui : **P** · Vidéo : [38-preferences-des-rapports.mp4](38-preferences-des-rapports.mp4) (0:59)

1. Modules › **Rapports avancés**.
2. **Rapport de fin de journée** : **Heure d'envoi**, **Canal** (**WhatsApp** / **Dans l'app**). Pareil pour **Rapport hebdomadaire** (jour + heure) et **Rapport d'inventaire**.
3. **Classement visible des vendeurs** : l'interrupteur partage le classement avec les employés.

### 39 — Classement des vendeurs
Qui : **P** ; **V** si le classement est partagé · Vidéos : [39-classement-des-vendeurs.mp4](39-classement-des-vendeurs.mp4) (1:01, propriétaire) et [39b-classement-vu-par-le-vendeur.mp4](39b-classement-vu-par-le-vendeur.mp4) (0:34, vendeuse)

1. Modules › **Classement**.
2. Période **Aujourd'hui / 7 jours / 30 jours / Plage**, critère **CA / Ventes / Panier**, boutique.
3. Le vendeur se voit avec « Vous » ; les autres vendeurs apparaissent sans leur nom (« Vendeur 2 »…).

### 40 — Rentabilité
Qui : **P** · Vidéo : [40-rentabilite.mp4](40-rentabilite.mp4) (1:09)

1. Modules › **Rentabilité** : période, boutique, marge brute, taux de marge, chiffre d'affaires.
2. **Produits** : tri **Marge % / Marge FCFA / CA / Unités** ; touchez un produit pour ses prix, son coût, sa marge sur 7 jours.
3. **Boutiques** : classement des boutiques par CA, ventes ou panier.

Astuce : renseignez les prix d'achat ; les ventes de produits sans prix d'achat sont signalées à part.

### 41 — Export CSV en ligne et hors ligne
Qui : **P** · Vidéo : [41-export-csv-en-ligne-et-hors-ligne.mp4](41-export-csv-en-ligne-et-hors-ligne.mp4) (2:54)

En ligne :
1. Modules › **Exports** : cochez les **Données à exporter** (ou **Tout**).
2. **Format** **CSV** (ou Excel, PDF pour un seul jeu à modèle), **Période**, **Boutique**, puis **Exporter**.
3. Le fichier se partage (fermez la feuille de partage avec Retour si vous ne voulez rien envoyer) ; il reste dans **Mes exports**.

Hors connexion :
1. Le même écran devient « Hors ligne : export depuis le téléphone » : jeux gardés sur le téléphone, avec leur nombre de lignes.
2. Cochez, choisissez période et boutique, puis **Exporter en CSV**.

### 42 — Journal d'audit (« qui a fait quoi »)
Qui : **P** · Vidéo : [42-journal-d-audit.mp4](42-journal-d-audit.mp4) (0:55)

1. Modules › **Journal d'audit** : une phrase par action (« Vous avez enregistré une vente de 2 000 FCFA », « Awa Ngono a vendu… »), groupées par jour.
2. Filtres : recherche, dates, boutique, employé, objet, action.
3. Touchez une ligne : rubriques **QUI** (nom, rôle, appareil), **QUOI**, **SUR QUOI**, **QUAND ET OÙ** (date, boutique, source), **CHANGEMENTS** (avant / après).
4. **Voir la vente** ouvre la vente concernée.

### 43 — Notifications
Qui : **P**, **G**, **V** · Vidéo : [43-notifications.mp4](43-notifications.mp4) (1:00)

1. Cloche en haut à droite de l'accueil (le chiffre = non lues).
2. Touchez une notification : elle ouvre le bon écran (clôture → historique des rapports, transfert → Transferts, stock bas → fiche du produit).
3. **Tout marquer comme lu**, ou la corbeille pour en supprimer une.

### 44 — Abonnement
Qui : **P** · Vidéo : [44-abonnement.mp4](44-abonnement.mp4) (0:38)

1. Profil › **Plan …** : forfait, dates, utilisation (boutiques, produits, membres) et avantages inclus.
2. **Changer de plan** : offres sur **1 mois / 3 mois / 1 an**. Rien n'est payé tant que vous ne choisissez pas un plan.

### 45 — Appareils connectés
Qui : **P**, **G**, **V** (ses propres sessions) · Vidéo : [45-appareils-connectes.mp4](45-appareils-connectes.mp4) (0:39)

1. Profil › **Appareils connectés** : vos sessions ouvertes, « Cet appareil » en tête.
2. **Déconnecter** sous un appareil, puis confirmez **Déconnecter**. Ou, en haut, déconnectez tous les autres appareils.

Astuce : à faire après la perte ou le vol d'un téléphone.

### 46 — Supprimer le compte, puis annuler
Qui : **P** · Vidéo : [46-supprimer-le-compte-puis-annuler.mp4](46-supprimer-le-compte-puis-annuler.mp4) (0:57)

1. Profil › **Paramètres** › **ZONE DE DANGER** › **Supprimer mon compte**.
2. Lisez ce qui sera supprimé, tapez votre numéro, touchez **Supprimer mon compte**.
3. L'entreprise passe en lecture seule ; le bandeau « Suppression prévue le … » reste 30 jours.
4. Pour revenir en arrière : **Annuler la suppression** (« Suppression annulée : l'entreprise est de nouveau active »).

---

## Ce qui n'a pas été filmé

- **Créer un entrepôt** : l'entreprise en a déjà un (Magasin Logbaba) et il ne peut y en avoir qu'un ; le clip 06 montre le message.
- **Facturation** (factures, devis) : module coupé par le propriétaire dans cette entreprise, laissé coupé.
- Envoi réel d'un rapport, d'un export ou d'un ticket : la feuille de partage est fermée sans rien envoyer.

## Défauts vus pendant les tutoriels

Les quatre défauts vus au premier tournage sont **corrigés** (app `768ef8b` et `0fdd480`, versionCode 11), vérifiés sur le Redmi (D1 à D3) et l'émulateur (D4), et les clips concernés refaits. Les captures d'origine restent dans `defauts/` (non versionnées, à côté des vidéos).

| # | Écran | Constat | État |
|---|---|---|---|
| D1 | Rôles et permissions › Nouveau rôle | Retoucher **Basé sur › Employé** cochait les droits de facturation du rôle de base (module coupé) et **Enregistrer** échouait : « Un des droits choisis n'est pas disponible pour votre entreprise. » | corrigé : seuls les droits des modules actifs sont cochés, comptés et envoyés ; retoucher le rôle déjà choisi ne change rien (clip 08) |
| D2 | Équipe › fiche d'un membre | La carte **Rôle personnalisé** affichait toujours « Aucun » (elle cherchait le membre avec l'identifiant du compte). | corrigé : la carte montre le rôle du membre et le changement depuis la carte est enregistré (clip 09) |
| D3 | Clients › Afficher les archivés | Nom du client archivé coupé (« Mme … »), numéro sur deux lignes : **Restaurer** prenait presque toute la carte. | corrigé : bouton **Restaurer** à la largeur de son libellé, nom et numéro en entier (clip 34) |
| D4 | Opérations bloquées › Supprimer | Boutons coupés : « Exporter d'a… », « Continuer sa… », « Supprimer définitive… ». | corrigé : libellés longs = boutons l'un sous l'autre, pleine largeur ; libellés courts = paire côte à côte (clip 33) |
