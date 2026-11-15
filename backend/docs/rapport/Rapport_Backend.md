# Rapport technique de la partie backend

**Projet : Smart Football Academy**
**Équipe : équipe projet — développement backend**
**Date : 16 novembre 2026**
**Référence fonctionnelle : cahier des charges PDF transmis par le commanditaire, 16 pages**

Ce rapport décrit le backend présent dans le dépôt, ses règles métier, ses contrôles techniques et les validations disponibles. Il distingue les capacités effectivement implémentées des intégrations et des critères de recette restant à démontrer. Les modifications concernent le répertoire `backend/`. Les applications web, mobile, le moteur d’intelligence artificielle et les modèles DevOps existants constituent des périmètres distincts.

## 1. Synthèse de réalisation

Le backend fournit les API nécessaires à la gestion d’une académie de football : organisation, joueurs, entraînements et matchs, dossiers médicaux, facturation, communication, vidéos et rapports de performance. Il met en place une authentification centralisée, une séparation des académies, des restrictions par rôle et par équipe, une persistance PostgreSQL et des échanges asynchrones durables.

La topologie nominale comprend **sept services métier et une passerelle API**. Le module joueurs historique reste présent dans le projet Maven, mais s’exécute par défaut à l’intérieur du service académie. Les données médicales et financières disposent de bases et d’identifiants de connexion distincts.

Les API et leurs validations peuvent être exercées localement. En revanche, les interfaces web et mobile utilisent encore leurs services de démonstration ; leur affichage ne constitue donc pas une preuve d’intégration avec ces API. Le traitement automatique des vidéos dépend d’un worker IA qui n’est pas fourni dans le code applicatif actuel. Les paiements et canaux externes nécessitent également des comptes et une recette chez leurs fournisseurs.

La matrice détaillée entre exigences du PDF, implémentation et acceptation restante est maintenue dans [la couverture des exigences](../requirements-coverage.md).

## 2. Référence fonctionnelle et limites de responsabilité

Le document de référence est le fichier **« cahier_des_charges (2) (2).pdf »** fourni par l’utilisateur. Les exigences fonctionnelles des sections 4 à 7 et les choix d’architecture de la section 9 orientent le développement. Un document antérieur provisoire ne constitue pas la base de recette.

Le périmètre backend comprend les modèles métier, migrations, API, permissions, échanges entre services, intégrations serveurs, documentation et vérifications associées. La reprise des changements du collègue côté frontend a donné lieu à une adaptation du contrat d’identité et à des corrections backend ; elle n’a pas ajouté de branchement HTTP dans les clients.

| Domaine du cahier des charges | Réponse backend | Acceptation complémentaire |
| --- | --- | --- |
| Identité et administration | JWT, rôles, MFA du personnel, invitations, paramètres | Parcours d’identité dans les interfaces finales |
| Joueurs et activité sportive | Dossiers, équipes, consentements, séances, présences, matchs | Écrans connectés et synchronisation mobile |
| Facturation et communication | Factures, échéances, reçus, messages et notifications | Recette marchande et fournisseurs de diffusion |
| Vidéo et performance | Dépôt privé, jobs, réception et validation de résultats | Worker IA, modèles et matchs filmés de référence |
| Sécurité et exploitation | Isolation, chiffrement, audit, supervision, reprise des événements | Infrastructure de production et campagnes de recette |

La présence d’une API ne vaut pas validation de l’ensemble du parcours utilisateur. Les objectifs de performance, de disponibilité, de qualité IA, de couverture de tests et de protection des données doivent être mesurés ou validés dans leurs conditions de déploiement.

## 3. Architecture et découpage des services

La passerelle reçoit les appels des clients, vérifie les jetons et dirige les requêtes vers les services métier. Chaque service vérifie également les autorisations nécessaires à ses propres opérations. Keycloak assure l’identité ; PostgreSQL conserve les données métier ; RabbitMQ transporte les événements ; Redis sert notamment aux quotas et au cache ; MinIO stocke les objets privés.

```mermaid
flowchart TD
    Clients[Applications web et mobile<br/>Branchement API à réaliser] --> Gateway[Passerelle API]
    Clients --> Identity[Keycloak : identité et MFA]
    Gateway --> Academy[Académie et bibliothèque joueurs]
    Gateway --> Training[Entraînements et matchs]
    Gateway --> Video[Vidéos]
    Gateway --> Analytics[Analytique]
    Gateway --> Notifications[Notifications]
    Gateway --> Medical[Médical]
    Gateway --> Payment[Paiements]
    Academy --> AcademyDB[(academy_db)]
    Training --> TrainingDB[(training_match_db)]
    Video --> VideoDB[(video_db)]
    Analytics --> AnalyticsDB[(analytics_db)]
    Notifications --> NotificationDB[(notification_db)]
    Medical --> MedicalDB[(medical_db)]
    Payment --> PaymentDB[(payment_db)]
    Gateway --> Redis[Redis]
    Academy --> Objects[MinIO privé et antivirus documents]
    Video --> Objects
    Video --> Broker[RabbitMQ : événements durables]
    Payment --> Broker
    Training --> Broker
    Academy --> Broker
    Broker --> Notifications
    Broker --> Analytics
    Broker -. Contrat prévu .-> Worker[Worker IA distinct à implémenter]
```

Le schéma représente les principaux flux ; les vérifications JWT, dépendances de lecture et outboxes ne sont pas toutes dessinées. Les services échangent directement en HTTP lorsque la décision exige une donnée de référence immédiate, par exemple la vérification d’un joueur avant facturation. Les événements conviennent aux conséquences différées, comme les rappels ou l’alimentation de projections.

| Déploiement | Responsabilité | Base métier |
| --- | --- | --- |
| `academy-service` avec `player-service` embarqué | Organisation, équipes, identité applicative, joueurs | `academy_db` |
| `training-match-service` | Séances, présences, rencontres | `training_match_db` |
| `video-service` | Vidéos, accès privés, jobs d’analyse | `video_db` |
| `analytics-service` | Résultats, validation et rapports | `analytics_db` |
| `notification-service` | Contacts, messagerie et livraisons | `notification_db` |
| `medical-service` | Dossiers cliniques, disponibilité et charge | `medical_db` |
| `payment-service` | Facturation et encaissements | `payment_db` |

Keycloak utilise sa propre base. Le JAR exécutable autonome du module joueurs est conservé pour compatibilité, sans ajouter un huitième service métier dans le déploiement nominal.

## 4. Socle technique et organisation du code

| Élément | Utilisation dans le projet |
| --- | --- |
| Java 21 et Spring Boot 3.3.4 | Applications, validation, sécurité, transactions et supervision |
| Spring Cloud 2023.0.3 | Routage et mécanismes de la passerelle |
| Maven Wrapper | Construction reproductible avec la distribution Maven épinglée |
| PostgreSQL, Hibernate et Flyway | Persistance, versions optimistes et migrations |
| Keycloak et OAuth 2.0/OIDC | Identité, PKCE, sessions et MFA |
| RabbitMQ | Événements, confirmations et files de rejet |
| Redis | Limitation de débit, cache et quota API externe |
| MinIO et ClamAV | Objets privés et analyse antivirus des documents |
| JUnit, Testcontainers et JaCoCo | Vérifications automatisées et mesure de couverture |
| OpenAPI et Actuator | Contrats consultables et état des applications |

Le répertoire `common-library/` regroupe les éléments transverses : contexte d’académie, sécurité, entités, dépôts protégés, erreurs structurées et outbox. Les répertoires `services/` portent les règles métier et leurs migrations. La passerelle possède son propre module. Les configurations locales, scripts et procédures se trouvent dans `config/`, `scripts/`, le fichier Compose et la documentation backend.

Ce partage de code ne supprime pas la propriété des données : chaque service conserve ses tables et expose ses propres contrats. La bibliothèque joueurs constitue une exception explicite de packaging au sein du domaine académie.

## 5. Modèle de données, migrations et concurrence

Les entités métier utilisent des identifiants UUID, un identifiant d’académie, des horodatages et, pour les modifications concurrentes, une version optimiste. Un client transmet la version attendue pour éviter qu’une mise à jour tardive écrase silencieusement celle d’un autre utilisateur.

Flyway applique les migrations de chaque domaine. Les migrations communes créent notamment le registre des académies et la table d’outbox. Les migrations PostgreSQL ajoutent les politiques de sécurité par ligne ; certains liens de contacts et d’équipes bénéficient de politiques complémentaires fondées sur leur propriétaire.

La séparation des données s’effectue à plusieurs niveaux : contexte issu du JWT vérifié, filtrage Hibernate, dépôts sécurisant les accès directs par identifiant et politiques PostgreSQL. Le contexte d’académie est transmis à chaque connexion via `app.academy_id`. Les comptes d’exécution des services ne sont ni superutilisateurs ni autorisés à contourner la RLS.

Une régression spécifique a été couverte pour les lectures natives par identifiant : les raccourcis usuels de JPA ne doivent pas permettre de retrouver une entité d’une autre académie. Les tâches planifiées parcourent explicitement les académies autorisées à partir du registre ; elles ne s’exécutent pas avec un périmètre métier implicite global.

La base et le stockage objet ne forment pas une transaction distribuée. Une politique d’expiration et de nettoyage des objets orphelins reste donc nécessaire en exploitation.

## 6. Identité, autorisations et protection des données

Les clients doivent utiliser **Authorization Code avec PKCE S256**. Les mots de passe, inscriptions, vérifications, réinitialisations, renouvellements et déconnexions relèvent de Keycloak. Le grant direct par mot de passe est désactivé. La configuration locale prévoit des jetons d’accès de quinze minutes et la rotation des jetons de renouvellement.

Les services vérifient la signature, l’émetteur, l’audience et les portées du JWT. Le personnel doit présenter le niveau d’assurance MFA attendu. Les rôles applicatifs comprennent notamment administrateur, directeur technique, entraîneur, médical, analyste, joueur et parent ; les permissions restent dépendantes de l’académie, des équipes et des enfants réellement autorisés.

L’endpoint `/api/v1/auth/me` conserve les claims OIDC et expose une projection exploitable par les clients : identité, rôle, équipes, joueurs, académie et états d’accès. `requiresTwoFactor` indique une MFA encore à accomplir ; il devient faux après vérification. `requiresAcademyAssignment` et `accessReady` distinguent un compte authentifié d’un compte effectivement autorisé. Ces indicateurs d’interface ne remplacent pas les contrôles serveur.

Les invitations utilisent un jeton opaque, stocké sous forme de condensat, valable 72 heures, révocable et à usage unique. L’acceptation exige l’identité vérifiée du destinataire. Le provisionnement place les portées protégées dans Keycloak et invalide les anciennes sessions avant une élévation de droits. Un fournisseur d’identité indisponible n’est pas considéré comme un provisionnement réussi.

Les données cliniques sensibles sont chiffrées en **AES-256-GCM**, avec un vecteur aléatoire et des données associées liant l’enregistrement à son académie. Les lectures et écritures sont auditées. La conservation de la clé, sa sauvegarde et sa rotation doivent être organisées avec les sauvegardes de la base.

## 7. Académie, joueurs et parcours d’inscription

Le domaine académie gère les antennes, installations, entraîneurs, équipes, saisons et paramètres. Les créations et modifications vérifient les références ; les catégories U9 à U19 et les saisons sont contrôlées. Le tableau de bord combine des données locales et des résumés distants bornés, avec un état explicite lorsqu’une dépendance est indisponible.

Les dossiers joueurs contiennent les informations d’identité et sportives, une équipe principale et des appartenances supplémentaires. Le périmètre d’un entraîneur prend en compte ces deux formes d’affectation. En mode embarqué, la validation d’équipe réutilise la transaction SQL locale ; cela évite une dépendance HTTP du service à lui-même. Le mode autonome conserve un appel authentifié et limité dans le temps.

Les responsables légaux et consentements sont suivis séparément. Les finalités incluent le compte, la captation vidéo, l’analyse IA et le profil public. Un consentement est daté et révocable ; la règle distingue le représentant d’un mineur et le joueur majeur.

Le parcours d’inscription suit les conditions suivantes :

1. Un parent vérifié dépose la préinscription et établit son lien de responsable.
2. Un administrateur examine et approuve le dossier.
3. Le consentement requis pour le compte et le paiement confirmé sont enregistrés.
4. L’inscription devient active lorsque les conditions sont réunies ; la réception répétée d’un événement de paiement ne crée pas d’activation supplémentaire.

L’accès aux services médicaux et financiers exige en complément que les enfants autorisés figurent dans les portées protégées de l’identité. Les documents acceptent PDF, JPEG et PNG, jusqu’à 20 Mo, avec contrôle de signature, analyse ClamAV obligatoire et stockage privé. Les mesures physiques et évaluations techniques conservent leur historique.

## 8. Entraînements, présences et rencontres

Le service sportif gère séances, exercices, horaires, changements d’état et conflits de planification. Les listes de joueurs sont validées auprès du domaine de référence. Les présences utilisent quatre états : présent, absent, en retard et blessé.

Le protocole de synchronisation accepte un identifiant d’opération et une version de base. Le rejeu d’une même opération est idempotent ; une version devenue obsolète produit un conflit à résoudre. Cette capacité serveur permet de construire un mode hors connexion, mais la file d’attente locale, la reprise réseau et l’écran de résolution restent à implémenter dans le mobile.

Les rencontres regroupent convocations, publication, formation, composition, résultat, buteurs et temps de jeu. Des événements signalent les présences et les étapes significatives aux services consommateurs. Le résumé d’assiduité se fonde sur les présences effectivement renseignées : les séances annulées et les cases non saisies ne sont pas transformées en absences. Sans dénominateur exploitable, le taux est absent plutôt qu’artificiellement nul.

Les exports PDF et XLSX des présences respectent les équipes autorisées, sont bornés et excluent les notes privées. La vérification du calendrier, des joueurs et des versions reste appliquée aux opérations issues d’un futur client connecté.

## 9. Dossier médical, disponibilité et charge

Le service médical conserve les informations cliniques dans une base dédiée. Les permissions distinguent le contenu médical détaillé des informations sportives de disponibilité. Le personnel médical et la famille autorisée peuvent consulter les détails prévus ; un administrateur ne reçoit pas automatiquement l’accès clinique. Un entraîneur accède à la disponibilité des joueurs de ses équipes, y compris les appartenances supplémentaires autorisées.

Les fonctions couvrent les blessures, leurs dates et états, la récupération, la disponibilité et les charges de séance. La charge est calculée à partir de la durée et du RPE déclaré. Les fenêtres aiguë de sept jours, chronique de vingt-huit jours et le ratio ACWR reposent sur une arithmétique déterministe.

Ces indicateurs servent au suivi de données saisies. Le code ne fournit ni diagnostic médical, ni prédiction entraînée de blessure, ni explication SHAP produite par un modèle absent. Toute interprétation clinique et toute validation d’un modèle futur relèvent d’un périmètre dédié.

Les créations et les contrôles d’équipe concernés vérifient la référence joueur auprès du domaine académie ; les lectures restent soumises aux restrictions d’académie, de rôle et de famille. Les erreurs de périmètre ou de dépendance ne sont pas converties en autorisation. Les audits et le chiffrement apportent des contrôles applicatifs, sans se substituer aux procédures d’accès, de sauvegarde et de conservation de l’exploitant.

## 10. Facturation et communication

La facturation gère des montants décimaux en MAD, factures, échéanciers mensuels ou annuels et jusqu’à vingt-quatre échéances. Le joueur est vérifié avant toute création. Une référence absente ou étrangère est refusée ; une dépendance indisponible interrompt l’opération sans persistance partielle.

Les encaissements espèces ou virement nécessitent un administrateur, la version attendue et une clé d’idempotence. Une facture réglée ne peut pas être réécrite comme un encaissement neuf. Les reçus PDF correspondent à des paiements effectifs. Les échéances impayées alimentent des événements de rappel ; les exports financiers respectent les permissions.

L’adaptateur YouCan Pay prévoit tokenisation, contrôle HMAC du callback brut et vérification indépendante de la transaction côté fournisseur : commande, montant exact, devise et état attendu. Les notifications répétées sont dédupliquées. Les données de carte ne transitent pas par les formulaires métier du backend. Les clés marchandes ne sont pas configurées dans la prévisualisation ; le parcours réel nécessite une recette. La vérification documentée des callbacks exige le mode réel, ce qui limite la validation de bout en bout en sandbox. CMI et Payzone ne sont pas implémentés.

La communication fournit contacts vérifiés, préférences, annonces, messagerie personnel-famille et boîte de réception persistante avec lecture par propriétaire. Les messages entre personnel et familles respectent les équipes communes. Les événements d’absence, de paiement ou de rapport validé peuvent déclencher une notification.

Le canal interne est durable et SMTP est vérifiable avec Mailpit en local. Les passerelles HTTPS de push, SMS et WhatsApp restent à configurer. Une livraison sans fournisseur est marquée non prise en charge ; un refus de préférence est ignoré explicitement. Les échecs font l’objet de reprises bornées, puis d’un état d’échec et d’une reprise manuelle possible. SMTP ne garantit pas une livraison exactement une fois après un arrêt au mauvais moment.

## 11. Vidéos, analyses et validation humaine

Les vidéos sont stockées dans des objets privés, avec contrôle de taille, de signature et de consentement. Le service fournit un transfert direct, une URL de dépôt signée et un véritable transfert S3 multipart reprenable. Ce dernier conserve une session limitée, vérifie l’ordre des parties et les ETags, puis contrôle les métadonnées et le contenu avant validation finale.

Le dépôt validé crée un job d’analyse durable. Ses états distinguent la mise en attente, la confirmation d’envoi au broker, le succès et l’échec. **Un état envoyé au broker ne signifie pas qu’une analyse a été réalisée.** Le worker chargé du transcodage, de la détection, du suivi, de la calibration, de l’OCR et des traitements de modèles reste absent.

Les vidéos brutes sont réservées au personnel autorisé. La lecture utilise une URL temporaire et un audit ; le téléchargement est désactivé par défaut. Cette restriction ne constitue pas une protection DRM. La durée de conservation, de 365 jours par défaut, peut être modifiée par académie et propagée par événement. Les règles affectent aussi les vidéos existantes et leur accès ; une tâche purge les objets arrivés à échéance.

L’analytique accepte des résultats réellement produits, corrélés à une demande, une vidéo, un job et une équipe. Elle contrôle version de schéma, identifiants, dates, métriques, version du modèle et unicité des suivis. Elle stocke indicateurs, cartes de chaleur et confiances reçues, sans les inventer.

Un entraîneur autorisé associe les suivis aux joueurs de l’équipe et approuve le rapport. Un changement d’identification retire la validation antérieure. Les familles ne reçoivent que les rapports validés et encore couverts par le consentement. La progression et la similarité sont calculées à partir des échantillons disponibles, dans des limites de taille explicites. L’adaptateur API-Football possède cache, quota, délais et circuit de protection, mais aucune disponibilité fournisseur réelle n’est démontrée sans clé.

## 12. Contrats API, événements et fichiers exportés

Les routes métier portent le préfixe `/api/v1`. Les listes utilisent `page`, `size` et `sort`, les identifiants sont des UUID, les dates suivent ISO 8601 et les versions participent au contrôle de concurrence. Chaque service expose son OpenAPI authentifié ; la passerelle propose `/api/v1/openapi/{service}` pour les sept domaines.

| Groupe | Racines principales |
| --- | --- |
| Organisation et identité | `/auth`, `/branches`, `/facilities`, `/coaches`, `/teams`, `/seasons`, `/settings`, `/invitations`, `/dashboard` |
| Joueurs | `/players`, `/player-preregistrations`, `/evaluation-criteria` |
| Activité sportive | `/trainings`, `/matches`, `/exercises` |
| Médical | `/medical/players/{playerId}` |
| Financier | `/payments`, `/payment-plans`, `/payment-webhooks/youcanpay/{academyId}` |
| Communication | `/notifications`, `/announcements` |
| Médias et résultats | `/videos`, `/analytics` |

Les erreurs MVC suivent une structure `application/problem+json`. Les cas usuels comprennent validation `400`, accès refusé `403`, ressource introuvable `404`, conflit de version ou d’intégrité `409` et fichier trop volumineux `413`. Les jetons absents ou invalides sont traités par la couche de sécurité. Les dépendances externes indispensables indisponibles peuvent produire `503`.

Un événement de domaine comprend un UUID d’événement, une version de schéma, un type, une académie, une date et une charge utile. La modification métier et l’écriture d’outbox appartiennent à la même transaction SQL. Le diffuseur attend le routage et la confirmation du broker, puis reprend avec temporisation progressive en cas d’échec. La livraison est **au moins une fois** : les consommateurs dédupliquent les événements et les files de rejet permettent l’examen et le rejeu après correction.

Les exports PDF/XLSX portent sur les données effectivement autorisées : joueurs, finances, présences et rapports. Les listes sont limitées à 5 000 lignes ; les filtres permettent de réduire les extractions. Les PDF incluent les polices nécessaires, dont l’arabe façonné. Les cellules de texte XLSX ne deviennent pas des formules exécutables.

## 13. Méthode et résultats de validation

La validation combine tests ciblés, construction Maven, migrations, vérifications PostgreSQL et essais locaux sur les services réels. Les contrôles sont choisis autour des risques métier et de sécurité : académie étrangère, équipe étrangère, enfant non autorisé, version concurrente, opération répétée, consentement retiré et fournisseur indisponible.

| Niveau | Objet des vérifications |
| --- | --- |
| Tests métier et sécurité | Rôles, périmètres, transitions, idempotence, concurrence et limites |
| Persistance et migration | Schémas H2, migrations et compatibilité des modèles |
| PostgreSQL réel | Testcontainers avec utilisateur non privilégié, lectures et écritures sous RLS |
| Contrats de fournisseurs | HMAC, réponses contrôlées, erreurs et refus sans succès artificiel |
| Fichiers et stockage | Lecture PDF/XLSX, formules, multipart et signatures sur hôte public |
| Vérifications locales | Démarrage des services, identité réelle et opérations SQL autorisées |

**Résultats de la campagne finale**

| Module | Tests exécutés | Échecs / erreurs | Ignorés | Couverture des lignes |
| --- | ---: | ---: | ---: | ---: |
| Bibliothèque commune | 13 | 0 / 0 | 0 | 60,2 % |
| Passerelle API | 3 | 0 / 0 | 0 | 64,5 % |
| Bibliothèque joueurs | 16 | 0 / 0 | 0 | 72,9 % |
| Académie | 21 | 0 / 0 | 0 | 74,9 % |
| Entraînements et matchs | 13 | 0 / 0 | 0 | 73,4 % |
| Vidéos | 11 | 0 / 0 | 0 | 52,4 % |
| Analytique | 8 | 0 / 0 | 0 | 65,5 % |
| Notifications | 14 | 0 / 0 | 0 | 75,9 % |
| Médical | 7 | 0 / 0 | 0 | 77,9 % |
| Paiements | 21 | 0 / 0 | 0 | 82,1 % |
| **Total** | **127** | **0 / 0** | **0** | Mesure par module |

La campagne finale du **16 novembre 2026**, exécutée avec Java 21.0.13 et `./mvnw.cmd -B test`, s’est terminée par **BUILD SUCCESS** : **127 tests réussis, aucun échec, aucune erreur et aucun test ignoré**. Le test PostgreSQL sous Testcontainers a été exécuté avec Docker actif. Une construction complète `clean verify` et les paquets applicatifs avaient également été validés au cours de la préparation ; la dernière campagne utilise la phase `test` afin de conserver les JAR de la prévisualisation locale en cours d’exécution.

Les chiffres de couverture proviennent des compteurs de lignes JaCoCo des modules de cette campagne. **L’objectif de 80 % n’est pas atteint dans neuf modules sur dix** ; seul le module paiements dépasse ce seuil. Ce résultat est une limite mesurée de la livraison. Les résultats structurés sont conservés dans [validation-results.json](validation-results.json).

Le test PostgreSQL vérifie notamment le refus d’une insertion avec académie incohérente et l’isolation des accès directs. H2 accélère les tests mais ne remplace pas cette preuve sur PostgreSQL. Les vérifications d’URL signée de document couvrent la distinction entre le point d’accès interne au stockage et l’adresse accessible au navigateur.

Les essais locaux documentés ont également exercé l’identité Keycloak avec PKCE et TOTP, la projection d’identité, des créations/lectures/suppressions de données d’académie, le stockage privé avec refus anonyme et la réponse de ClamAV. Les données synthétiques de ces essais ont été retirées.

L’objectif de **80 % de couverture backend** appartient aux critères qualité. Il ne doit pas être déclaré atteint sans lecture des rapports JaCoCo correspondants. Les tests ne démontrent pas à eux seuls la charge de 500 utilisateurs, la latence p95, la qualité des modèles IA ou les engagements de disponibilité.

## 14. Exécution locale et configuration

Les prérequis sont Java 21, Python 3 et Docker Desktop actif. Depuis `backend/`, le démarrage standard documenté est :

```powershell
python scripts/configure_local.py
.\mvnw.cmd clean verify
docker compose --env-file .env up --build -d
```

Le script génère les secrets locaux indépendants et conserve un fichier `.env` déjà présent. Ce fichier reste exclu de Git ; `.env.example` décrit les variables sans constituer une configuration de production. Le stockage objet est construit à partir de la version source MinIO épinglée ; le premier build nécessite un accès réseau et peut être plus long.

Les buckets `sfa-videos` et `sfa-documents` doivent rester privés. Les dépôts navigateur exigent une configuration CORS adaptée et l’exposition de l’ETag pour le multipart. L’émetteur public Keycloak doit correspondre à l’URL réellement utilisée ; le point d’accès public MinIO employé pour signer les liens doit être joignable par le navigateur. ClamAV doit avoir terminé l’initialisation de ses signatures avant l’ingestion des documents.

| Composant | Configuration locale standard | Prévisualisation isolée |
| --- | --- | --- |
| Application web existante | Démarrage dans son projet | `http://localhost:4200/connexion` |
| Passerelle | `http://localhost:8080` | `http://localhost:19159` |
| Keycloak | `http://localhost:8081` | `http://localhost:19158` |
| MinIO API / console | `9000` / `9001` | `19154` / `19155` |
| Mailpit, interface de courrier | `8025` | `19157` |
| PostgreSQL | `5432` | `19150` |
| Redis | `6379` | `19151` |
| RabbitMQ, AMQP / console | `5672` / `15672` | `19152` / `19153` |

La prévisualisation utilise des ports distincts afin de coexister avec les autres projets locaux. Les services Java métier y utilisent `19291` pour académie/joueurs, puis `19283` à `19288` pour entraînements, vidéo, analytique, notifications, médical et paiements. En exécution native standard, les ports correspondants sont `8091`, puis `8083` à `8088`. Les conteneurs applicatifs utilisent leur port interne `8080` et le Compose nominal publie la passerelle.

La route `/actuator/health/liveness` permet de contrôler la présence du processus. La configuration OIDC publique est disponible à `/api/v1/auth/config`. Les métriques et ressources métier conservent leurs contrôles d’accès. Les vérifications de prévisualisation sont détaillées dans [la procédure locale](../local-preview.md), sans constituer un branchement des clients.

## 15. État réel des fonctionnalités et intégrations

| Fonctionnalité | État backend | Limite actuelle du système complet |
| --- | --- | --- |
| Identité et MFA du personnel | Contrats et contrôles Keycloak disponibles | Clients à connecter au parcours OIDC réel |
| Académie, équipes et joueurs | API persistantes et permissions implémentées | Données d’interface encore simulées |
| Présences et synchronisation | API versionnée, idempotence et conflits | File hors connexion et résolution mobile absentes |
| Dossier médical | Chiffrement, audit, périmètres et calculs disponibles | Écrans et procédure opérationnelle à valider |
| Facturation et reçus | Livre de factures et encaissements disponibles | Paiement marchand à accepter avec clés réelles |
| Notifications internes et SMTP local | Persistance et livraison locale disponibles | Push, SMS et WhatsApp sans fournisseur configuré |
| Dépôt vidéo et jobs | Stockage privé et dispatch durable disponibles | Worker IA absent ; aucun résultat automatique promis |
| Validation de rapports et exports | Contrats, autorisations et génération disponibles | Alimentation par worker et écran entraîneur à connecter |
| Données API-Football | Adaptateur et protections implémentés | Clé et recette externe manquantes |
| Exigences non fonctionnelles de production | Mécanismes techniques présents | Mesures et recette d’exploitation à réaliser |

Le prototype navigateur possède ses propres comptes, données et états locaux. Sa vérification visuelle et sa connexion de démonstration ne prouvent pas une authentification backend. Le hachage de mot de passe dans ce prototype et sa vérification simulée de code ne sont pas les mécanismes d’identité du serveur. Les contrats de remplacement sont décrits dans [le guide d’intégration frontend](../frontend-integration.md).

Le répertoire IA actuel fournit un socle de dépendances et d’outillage, sans worker applicatif réalisant les analyses annoncées. Aucun résultat sportif fictif n’a été ajouté pour masquer cette dépendance. Les clés API-Football, YouCan Pay et les passerelles de diffusion externes ne sont pas configurées dans la prévisualisation.

## 16. Livraison, CI et conditions de mise en production

Les sources backend sont organisées pour revue, construction et déploiement local. Une publication Git livre ces sources et leur documentation ; elle ne déploie pas automatiquement une plateforme pleinement acceptée. La mise en production nécessite une recette distincte de la publication du code.

Le workflow CI backend existant utilise Java 21, Maven et JaCoCo. Sa matrice de publication provient toutefois du socle initial et n’inclut pas encore les nouveaux services médical et paiements ; elle conserve aussi l’ancien découpage autonome des joueurs. Son étape Sonar neutralise les erreurs de scan et ne permet pas d’affirmer qu’une quality gate a été franchie. Les modèles DevOps historiques n’ont pas été réécrits dans le périmètre backend.

Les conditions suivantes restent nécessaires à une recette de production :

1. Brancher web et mobile sur OIDC, les API, leurs identifiants et leurs erreurs ; tester les rôles et parcours complets.
2. Livrer le worker IA, les modèles et les contrats versionnés ; valider la qualité sur des vidéos de référence et les délais de traitement.
3. Configurer les fournisseurs externes, les callbacks HTTPS et les préférences, puis réaliser les essais marchands et de diffusion.
4. Adapter les manifests et la CI aux sept domaines, aux secrets, aux origines autorisées, aux ports et aux sondes de santé.
5. Mettre en place TLS, restrictions réseau, supervision, alertes, politiques d’objets et sauvegardes, puis tester une restauration avec la clé médicale.
6. Mesurer la charge, le p95, la disponibilité et les objectifs RPO/RTO ; publier la couverture et traiter les écarts.
7. Faire accepter les procédures de consentement, conservation, accès, export et suppression, ainsi que les démarches de protection des données et la campagne de sécurité prévues au cahier des charges.

Ces points sont des travaux d’intégration et de recette identifiés. Le rapport ne certifie ni une disponibilité de 99,5 %, ni une conformité juridique, ni un audit ASVS ou un pentest qui n’a pas été réalisé.

## 17. Références de maintenance

Les fichiers suivants permettent de vérifier les décisions et de maintenir les contrats sans dépendre de ce rapport :

| Sujet | Référence dans le dépôt |
| --- | --- |
| Construction, lancement et topologie | [README backend](../../README.md), [POM parent](../../pom.xml), [Compose](../../compose.yaml) |
| Correspondance au cahier des charges | [Matrice de couverture](../requirements-coverage.md) |
| Identité et limites des clients | [Contrat d’intégration frontend](../frontend-integration.md) |
| Prévisualisation et vérifications réelles | [Documentation locale](../local-preview.md) |
| Académie et bibliothèque joueurs | [Académie](../../services/academy-service/README.md), [Joueurs](../../services/player-service/README.md) |
| Activité sportive et médical | [Entraînements et matchs](../../services/training-match-service/README.md), [Médical](../../services/medical-service/README.md) |
| Finance et communication | [Paiements](../../services/payment-service/README.md), [Notifications](../../services/notification-service/README.md) |
| Vidéo et résultats | [Vidéo](../../services/video-service/README.md), [Analytique](../../services/analytics-service/README.md) |
| Sécurité, persistance et événements communs | [Bibliothèque commune](../../common-library/src/main/java/com/smartfootball/common) |
| État de la CI existante | [Workflow backend](../../../.github/workflows/ci-backend.yml) |

Le README de chaque service précise les routes et cas particuliers. Le contrat OpenAPI de l’application construite reste la référence exécutable pour les schémas de requête et de réponse. La matrice de couverture et les rapports de tests doivent être actualisés lors de chaque évolution ayant un effet sur l’acceptation.
