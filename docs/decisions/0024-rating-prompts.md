# 0024: Asking for ratings

Date: 2026-12-29

## Decision

- **Home asks.** Under the banners, about one app at a time: "How is Stremio?", five stars, "Not now".
  Only apps that are on this TV from the listed publisher, for at least a day, and not rated. The newest first.
- **It asks little.** Each app once. After a rating the next question waits a day, after "Not now" a week.
  A question nobody answers goes after three days. This is kept on the TV (`util/RatePrompts.kt`).
- **App page.** An installed app has its stars right under the buttons. The full ratings stay further down.
- **After a like.** The app page asks for stars in the words beside them. On Home the card appears for that
  app, if it's installed, without waiting its turn.
- Writing stays optional and on the phone.

## Counting

`record_app_event` also takes `ask`, `ask_rate` and `ask_later`: once per app, day and TV, with the same
anonymous codes as page views (0016). Posters don't see them. They show whether people answer:

    select kind, sum(devices) from private.app_event_totals where kind like 'ask%' group by 1;

An `ask` without the other two was ignored. A question shown on three days counts three times.

Finished days are in that table; today's are in `private.app_events`.

## Banners and accessibility services

With any accessibility service on (button mappers and some launchers are ones), tv-material 1.0.1's Carousel
takes the focus at every change of banner, wherever on Home it was. So the banners don't move by themselves
on those TVs. Left and right still change them.

## Why

On 2026-12-29 there were 28 ratings from 6 people, against 162 likes from 95. The like button is beside
Install; the stars were pages further down, and nothing asked.
