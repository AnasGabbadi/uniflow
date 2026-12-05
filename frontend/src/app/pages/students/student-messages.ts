import { Etudiant } from '../../models/etudiant.model';

/** Textes de la suppression d'un étudiant, partagés par la liste et le détail (IP-86). */
type EtudiantNomme = Pick<Etudiant, 'prenom' | 'nom'>;

export function messageSuppressionEtudiant(etudiant: EtudiantNomme): string {
  return `Delete ${etudiant.prenom} ${etudiant.nom}? All their enrollments will also be deleted.`;
}

export function messageEtudiantSupprime(etudiant: EtudiantNomme): string {
  return `${etudiant.prenom} ${etudiant.nom} was deleted successfully.`;
}

/**
 * Clé de l'état de navigation qui transmet un message de succès à la liste des étudiants
 * (par exemple après une suppression depuis la page de détail).
 */
export const CLE_SUCCES_ETUDIANTS = 'succesEtudiants';
