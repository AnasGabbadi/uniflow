# Vérifie que les données PostgreSQL survivent à la recréation du pod (version PowerShell).
# Étapes : PVC lié -> écriture d'une ligne -> suppression du pod -> relecture de la ligne.
# Usage, depuis la racine du dépôt :  .\kubernetes\postgres\verifier-persistance.ps1
$ErrorActionPreference = "Stop"
$ns = "uniflow"

# Exécute du SQL dans le pod. Le SQL passe par l'entrée standard : évite les problèmes de guillemets.
function Sql([string]$requete) {
    $requete | kubectl exec -i -n $ns postgres-0 -- sh -c 'psql -U $POSTGRES_USER -d $POSTGRES_DB -tA'
    if ($LASTEXITCODE -ne 0) { throw "La requête SQL a échoué." }
}

Write-Host "1. PVC lié ?"
$phase = kubectl get pvc donnees-postgres-0 -n $ns -o jsonpath='{.status.phase}'
Write-Host "   donnees-postgres-0 : $phase"
if ($phase -ne "Bound") { throw "ECHEC : le PVC n'est pas Bound." }

Write-Host "2. Écriture d'une ligne de test"
$marqueur = "persistance-" + [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
Sql "CREATE TABLE IF NOT EXISTS test_persistance (valeur text);"
Sql "INSERT INTO test_persistance VALUES ('$marqueur');"

Write-Host "3. Suppression du pod postgres-0 (le StatefulSet le recrée)"
kubectl delete pod postgres-0 -n $ns
do { Start-Sleep -Seconds 1; kubectl get pod postgres-0 -n $ns 2>$null | Out-Null } until ($LASTEXITCODE -eq 0)
kubectl wait --for=condition=ready pod/postgres-0 -n $ns --timeout=180s

Write-Host "4. Relecture de la ligne de test"
$trouve = (Sql "SELECT valeur FROM test_persistance WHERE valeur = '$marqueur';") -join ""
if ($trouve.Trim() -eq $marqueur) {
    Write-Host "   OK : la donnée '$marqueur' existe toujours après la recréation du pod."
    Sql "DROP TABLE test_persistance;"
} else {
    throw "ECHEC : la donnée a disparu."
}
