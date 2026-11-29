# Crée (ou met à jour) le Secret Kubernetes "uniflow-db-secret" à partir de DB_USERNAME et DB_PASSWORD
# du fichier .env. Aucun fichier contenant le mot de passe n'est écrit sur le disque.
# Usage, depuis la racine du dépôt :  .\kubernetes\create-secret.ps1
param([string]$EnvFile = ".env")

if (-not (Test-Path $EnvFile)) { Write-Error "Fichier $EnvFile introuvable (copier .env.example en .env)."; exit 1 }

function Lire([string]$cle) {
    $ligne = Select-String -Path $EnvFile -Pattern "^$cle=" | Select-Object -First 1
    if ($ligne) { return $ligne.Line.Substring($cle.Length + 1) }
}

$utilisateur = Lire "DB_USERNAME"
$motDePasse  = Lire "DB_PASSWORD"
if (-not $utilisateur -or -not $motDePasse) { Write-Error "DB_USERNAME ou DB_PASSWORD manquant dans $EnvFile."; exit 1 }
if ($motDePasse -eq "change_me") { Write-Error "Remplacez change_me par un vrai mot de passe dans $EnvFile."; exit 1 }

kubectl create secret generic uniflow-db-secret `
  --namespace uniflow `
  --from-literal=DB_USERNAME="$utilisateur" `
  --from-literal=DB_PASSWORD="$motDePasse" `
  --dry-run=client -o yaml | kubectl apply -f -
