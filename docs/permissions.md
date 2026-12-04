# ShowPass Permissions Matrix

| Capability / Endpoint Group | Anonymous | USER | SCANNER | ORGANIZER | ADMIN |
| :--- | :---: | :---: | :---: | :---: | :---: |
| Catalog, Search, Seat Map (`GET /api/v1/events/**`, `/showtimes/*/seats`) | Yes | Yes | Yes | Yes | Yes |
| Waiting Room, Holds, Checkout, Orders, My Tickets, Transfers, Resale | No | Own only | Own only | Own only | Yes |
| Gate Verification & Offline Manifest (`/api/v1/gate/**`) | No | No | Assigned events only | Own events only | All events |
| Organizer Studio (`/api/v1/organizer/**`) | No | No | No | Own resources only | All resources |
| Admin Moderation, Organizer Approval & Audit Logs (`/api/v1/admin/**`) | No | No | No | No | Yes |
