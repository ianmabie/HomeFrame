# Frame 1.8 / code 9 source

This public guide describes source behavior and validation limits. Deployment and physical acceptance are independently managed operator actions. It makes no owner deployment-state claim.

## Controls

Use display settings for Auto, Lock current orientation and the four manual screen directions. The screen rotation action changes the interface. Photos has a separate **Rotate photo 90°** action for the selected photo. **Photo size → Fit** shows the entire photo; **Fill (centered)** uniformly covers the canvas and crops opposite edges equally. Fill does not stretch or invent image content. Each photo's angle and size are stored independently by card and immutable image identity. New/replaced images default to Fit. These preferences do not change display rotation, night/idle brightness or wake behavior.

## Cookbook and Meal Plan

Cookbook displays all stored recipe fields as native text with a photo in both orientations. Body text is at least 18sp, enlarging when space permits; explicit text pages handle genuine overflow. The reader preserves ingredients, steps, notes/safety/storage, credit, title and metadata. Search, categories, library pages and selected recipe remain independent.

Meal Plan uses exact hash-bound rectangles covering the whole original image. It neither OCRs nor invents recipe text. At a 768×1090 content canvas and font scale 1, the five recognized recipe images each fit one portrait page: a compact complete photo/credit header uses 20–28% of the height and the full recipe text follows at >=18sp. The overview genuinely needs multiple pages. Other sizes can require more pages.

When a complete raster text panel cannot fit at 18sp, recognized images and valid supported descriptors use explicit **Large print / Zoom** tile pages at the required scale. Previous/next controls walk all source panels in order, then overlapping rows and columns within each panel. The page's accessibility description announces the panel, row, column and instructions to revisit edge text in adjacent tiles. Neighboring tiles overlap by up to half a viewport (target 96 scaled pixels); clipped edges are intentional navigation windows, not omitted content. Each whole photo remains contained. Raster text cannot rewrap; at larger fonts the navigation can require many tiles. This is an explicit zoom presentation, not a promise of a one-page large-font recipe or searchable image text.

The selected source location is saved per card/content identity through Activity recreation and reflow. Rotation may change the page number because pages regroup; it restores a page containing that logical source location. Cookbook text-page state and photo/display preferences remain separate.

Unknown legacy images or invalid/unrecognized descriptors stay complete fitted originals. Such fallback does not promise 18sp readability. Recognized images do not silently degrade to a tiny fitted snapshot when large print is needed.

The publisher collects actual PDF text-span font sizes for each paragraph region, including the 17px eyebrow and 15px photo credit. The descriptor uses these measured minimums and binds to the exact image hash/dimensions. Strict schema, disjoint complete coverage, and exact weekly content approval remain required. Metadata is not approval. The gateway needs no change or restart for this descriptor.

## Validation limits

API23 compilation and host production-policy/view tests do not replace native Android text measurement, accessibility inspection or physical panel acceptance. The owner must verify the signed update, real Fit/Fill and photo rotation, portrait/landscape recipes, preserved private preferences/cache/polling, HOME after reboot, and transport closure. Updater activation stays compiled OFF; no companion installation is included.
