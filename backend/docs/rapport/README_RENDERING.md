# Régénération du rapport backend

La source éditable est `Rapport_Backend.md`. Le script génère le PDF A4, le
document Word éditable et le schéma d’architecture en PDF vectoriel, SVG et PNG.
Le schéma remplace le bloc Mermaid du rapport ; il est défini dans la fonction
`architecture()` du script et doit être adapté si la topologie évolue.

Depuis la racine du dépôt, avec Python 3.11 ou plus récent :

```powershell
python -m venv .venv-report
.venv-report/Scripts/python -m pip install -r backend/docs/rapport/requirements-report.txt
.venv-report/Scripts/python backend/docs/rapport/render_report.py
```

Sur Linux/macOS, remplacer `.venv-report/Scripts/python` par
`.venv-report/bin/python`. Le script utilise la police Noto Sans déjà présente
dans les ressources de `common-library` ; sa licence accompagne cette police.
La date de livraison est définie par la constante `DATE` dans le script.

Avant une nouvelle livraison, actualiser les résultats de tests et de couverture
dans la source Markdown et dans `validation-results.json`, puis régénérer les
documents. Après `.\mvnw.cmd -B -ntp clean verify` depuis `backend/`, exécuter
`python scripts/validation_summary.py` pour régénérer `validation-results.json`
à partir des rapports Surefire et JaCoCo réels, ou
`python scripts/validation_summary.py --check` pour vérifier qu'il correspond au
build courant. `python -m unittest discover -s scripts -p "test_*.py"` teste cet
outil. Les marqueurs `[[VALIDATION_…]]` empêchent une génération finale avec
des résultats incomplets. Pour une épreuve provisoire, utiliser `--draft` et
`--output-dir` vers un répertoire temporaire.

Contrôles appliqués à la génération : absence de marqueurs non résolus dans le
PDF, absence de page sans texte, en-têtes de tableaux répétés et cellules
réparties sur les pages. La table des matières est issue des titres de niveau 2 ;
les signets du PDF et les styles de titre du document Word permettent la
navigation. Une inspection visuelle reste nécessaire après toute modification
importante du contenu.
