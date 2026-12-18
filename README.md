# Bugetul familiei

Aplicație web pentru bugetul familiei (GitHub Pages + Supabase).

- `index.html`: aplicația
- `config.js`: adresa proiectului Supabase și cheia publică (publishable/anon)

Plățile ajung singure din notificările telefonului: MacroDroid trimite notificarea în tabelul `inbox`, iar aplicația o transformă în tranzacție și pune categoria după magazin. Când schimbi categoria unei plăți venite din telefon, aplicația ține minte magazinul și îl încadrează singură data viitoare.
