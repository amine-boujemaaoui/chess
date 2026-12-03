import { HttpErrorResponse } from '@angular/common/http';

/**
 * Message à afficher pour une erreur de l'API. Les erreurs métier du serveur (format ProblemDetail)
 * sont rédigées pour l'utilisateur ; les erreurs de validation et les erreurs internes restent génériques.
 */
export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return 'Le serveur est injoignable. Réessayez dans un instant.';
    }
    const detail: unknown = error.error?.detail;
    if (typeof detail === 'string' && error.status > 400 && error.status < 500) {
      return detail;
    }
    if (error.status === 400) {
      return 'La demande est invalide. Vérifiez les champs du formulaire.';
    }
  }
  return 'Une erreur inattendue est survenue.';
}
