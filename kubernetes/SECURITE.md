# Secrets et configuration : ce qu'il faut savoir

## Où va quoi

| Donnée | Où | Commité dans Git ? |
|---|---|---|
| URL JDBC, port, nom de la base (non sensibles) | ConfigMap `uniflow-config` (`configmap.yaml`) | Oui |
| Utilisateur et mot de passe de la base | Secret `uniflow-db-secret` | **Non** (seul le modèle `secret.yaml.example` est commité) |

Le Secret réel est créé à partir de votre fichier `.env` (ignoré par Git) avec `create-secret.sh` / `create-secret.ps1`,
ou à partir d'une copie locale `secret.yaml` (ignorée par Git via `kubernetes/.gitignore`).

## Un Secret Kubernetes n'est pas chiffré

Un objet Secret est **seulement encodé en base64**, ce qui n'est pas du chiffrement : n'importe qui qui peut le lire le décode en une commande.

```bash
kubectl get secret uniflow-db-secret -n uniflow -o jsonpath='{.data.DB_PASSWORD}' | base64 -d
```

Par défaut, Kubernetes **ne chiffre pas non plus les Secrets au repos** : ils sont stockés en clair (base64) dans etcd.
Sur Minikube, comme sur la plupart des clusters de développement, c'est le comportement par défaut.

Conséquences pratiques :
- Ne jamais commiter un manifeste contenant de vraies valeurs, même encodées en base64 : l'encodage ne protège rien.
- Limiter qui peut lire les Secrets (RBAC) : `get`/`list` sur les secrets donne accès aux mots de passe.
- Les valeurs injectées comme variables d'environnement sont visibles par quiconque peut exécuter `kubectl exec` dans le pod.

Pour un vrai environnement de production, on ajoute au minimum l'une de ces protections :
- chiffrement des Secrets au repos dans etcd (`EncryptionConfiguration`, ou option du fournisseur cloud) ;
- gestionnaire de secrets externe (External Secrets Operator, Vault, gestionnaire du cloud) ;
- Sealed Secrets, pour pouvoir commiter une version chiffrée.

Ici, l'objectif est un cluster local de développement : les mots de passe de `.env` doivent donc être des valeurs de test,
jamais des mots de passe réels utilisés ailleurs.

## Changer la configuration

Les variables d'environnement lues depuis une ConfigMap ou un Secret ne sont pas rechargées à chaud :
après une modification, redémarrer l'application.

```bash
kubectl apply -f kubernetes/configmap.yaml
kubectl rollout restart deployment/uniflow-backend -n uniflow
```
