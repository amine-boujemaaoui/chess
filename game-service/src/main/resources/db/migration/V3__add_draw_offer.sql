-- Couleur du joueur qui propose la nulle ; la proposition tombe au coup suivant.
ALTER TABLE game ADD COLUMN draw_offered_by VARCHAR(5) CHECK (draw_offered_by IN ('WHITE', 'BLACK'));
