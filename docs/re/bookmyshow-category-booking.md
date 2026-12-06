# Reverse-Engineering Study: BookMyShow Category-Specific Booking & Seat Selection

## Scope & Guardrails
Observed from public BookMyShow booking flows across Indian event categories (IPL/Cricket stadiums, IMAX/Multiplex cinemas, Arena Concerts, Stand-Up Comedy / Theatre auditoriums, and Workshops). Original ShowTime assets, colors (`#E23758`), and copy only.

## Verified Public UX Patterns by Category
1. **SPORTS (Cricket / Stadiums):**
   - **Two-Stage Stand-First Selection:** Fans first see an overhead **Stadium Bowl Map** with the central green pitch/outfield and clickable radial **Stand Wedges** (North, East, South, West stands/pavilions) colored by price tier.
   - Clicking a Stand either selects a GA stand quantity or zooms into that stand's row/seat grid with a **"Back to Stadium Overview"** action.
2. **MOVIES (Cinema / IMAX):**
   - **Quantity-First + Bottom Screen:** Fans pick **"How many seats?"** (`1..6`), then see rows (`A`, `B`, `C`...) grouped by tier (`Recliner`, `Gold`, `Silver`) facing a curved **Screen** at the bottom ("All eyes this way please!").
3. **CONCERTS (Live Music Arena / Festival):**
   - **Top Curved Stage + Thrust Runway:** Features prominent **Standing Fan Pit / GA** pass cards right in front of the stage, followed by tiered reserved seating behind.
4. **COMEDY / THEATRE (Club / Auditorium):**
   - **Spotlight Stage + Intimate Rows:** Compact proscenium stage at top with clear front-row/orchestra/balcony sightline grouping.
5. **WORKSHOPS (Studio / Masterclass):**
   - **Direct Pass & Kit Selector:** No seat grid — displays session pass options, included supplies/kit info, remaining spots, and a `+ / -` quantity stepper.
