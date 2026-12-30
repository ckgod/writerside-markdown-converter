## Markup

Write plain Markdown. Don't introduce XML elements such as `<tabs>`, `<procedure>`, or `<ui-path>`; elements that are already in the source stay.

- Give every fenced code block a language identifier. If the language isn't clear, use `text`.
- For a callout, write a blockquote and put the style on the next line. The styles are `note`, `tip`, and `warning`:

  ```
  > Back up the database first.
  {style="warning"}
  ```

  Use this only for text that the source already presents as a note, tip, or warning. An ordinary quote stays a plain blockquote.
- Write inline formulas as `$E=mc^2$` and block formulas between `$$` lines.
