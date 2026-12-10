# contentDescription audit (task 10)

All 64 `contentDescription = null` were reviewed. Fixed (interactive or state-bearing): favorite toggle on cards (add/remove), Semo send button, admin herb image preview, category dropdown arrow, expand/collapse icons (Help, blend picker), zoomable image preview. Strings are in `values/strings.xml` and `values-en/strings.xml` (`a11y_*`).
Left `null` on purpose (decorative, adjacent text or the parent button already carries the label): icons inside `GlassCircleButton`/buttons with their own description, leading/trailing icons of labelled text fields, avatar/badge icons next to text, card thumbnails inside clickable cards, splash/ambient art, empty-state illustrations.
