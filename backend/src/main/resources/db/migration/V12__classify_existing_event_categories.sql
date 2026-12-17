UPDATE campus_events
SET category = 'ARTS_CULTURE'
WHERE category = 'OTHER'
  AND (
    LOWER(title) LIKE '%cultural%'
    OR LOWER(title) LIKE '%culture%'
    OR LOWER(title) LIKE '%arts%'
    OR LOWER(title) LIKE '%festival%'
  );

UPDATE campus_events
SET category = 'SPORTS_RECREATION'
WHERE category = 'OTHER'
  AND (
    LOWER(title) LIKE '%intramural%'
    OR LOWER(title) LIKE '%sports%'
    OR LOWER(title) LIKE '%recreation%'
  );

UPDATE campus_events
SET category = 'LEADERSHIP'
WHERE category = 'OTHER'
  AND (
    LOWER(title) LIKE '%leadership%'
    OR LOWER(title) LIKE '%summit%'
  );

UPDATE campus_events
SET category = 'ACADEMIC'
WHERE category = 'OTHER'
  AND (
    LOWER(title) LIKE '%academic%'
    OR LOWER(title) LIKE '%research%'
    OR LOWER(title) LIKE '%workshop%'
  );
