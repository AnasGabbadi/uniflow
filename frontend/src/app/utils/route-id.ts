import { ActivatedRoute } from '@angular/router';

/** Entier strictement positif écrit en chiffres, sans zéro initial (« 7 », « 42 »). */
const ID_VALIDE = /^[1-9]\d*$/;

/**
 * Convertit un paramètre d'URL en identifiant, ou renvoie null s'il n'est pas un entier
 * strictement positif : « abc », « 0 », « -1 », « 1.5 », « 1e3 », « 07 », vide ou absent.
 */
export function convertirId(brut: string | null | undefined): number | null {
  if (brut == null || !ID_VALIDE.test(brut)) {
    return null;
  }
  const id = Number(brut);
  return Number.isSafeInteger(id) ? id : null;
}

/**
 * Identifiant lu dans la route (paramètre `id` par défaut), validé par `convertirId`.
 * Une page qui reçoit null n'appelle pas l'API et affiche « not found ».
 */
export function lireIdRoute(route: ActivatedRoute, parametre = 'id'): number | null {
  return convertirId(route.snapshot.paramMap.get(parametre));
}
