"""Football performance analysis core (GPU-free logic)."""
from .events import PossessionSegment, build_possession_segments, classify_events, summarise_target
from .kpis import clean_trajectory, compute_physical_kpis
from .heatmap import occupancy_grid, render_heatmap, sample_weights, zone_occupancy
from .quality import quality_report
from .owner import assign_owners_pitch, assign_owners_pitch_detailed
from .stitching import suggest_track_merges, apply_confirmed_merges
from .analytics import all_player_summary, team_compactness
from .report import build_report, compare_reports, summary_markdown, summary_html
from .performance import player_performance, compare_performance
__all__=["PossessionSegment","build_possession_segments","classify_events","summarise_target","clean_trajectory","compute_physical_kpis","occupancy_grid","render_heatmap","sample_weights","zone_occupancy","quality_report","assign_owners_pitch","assign_owners_pitch_detailed","suggest_track_merges","apply_confirmed_merges","all_player_summary","team_compactness","build_report","compare_reports","summary_markdown","summary_html","player_performance","compare_performance"]
__version__="0.5.0"
