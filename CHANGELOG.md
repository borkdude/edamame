# Changelog

For a list of breaking changes, check [here](#breaking-changes)

[Edamame](https://github.com/borkdude/edamame): configurable EDN and Clojure parser with location metadata and more

## Unreleased

- Add `:edamame/eof true` to the ex-data of errors at the end of input

## 1.6.45

- Keep the location metadata of a form after a reader tag or a `#?` read with `:read-cond :allow`

## 1.6.44

- Throw EOF errors for reader macros with missing forms at the end of input
- Performance: speed up parsing plain decimal numbers on the JVM [#155](https://github.com/borkdude/edamame/pull/155)
- Performance: build map literals with transients [#159](https://github.com/borkdude/edamame/pull/159)
- Performance: reduce allocations when tracking source locations [#161](https://github.com/borkdude/edamame/pull/161)
- Performance: build location metadata in one step for forms without metadata [#162](https://github.com/borkdude/edamame/pull/162)
- Require Clojure 1.10 or newer [#158](https://github.com/borkdude/edamame/pull/158)

## 1.6.43

- Do not resolve function literal params in a syntax quote

## 1.6.42

- Speed up parsing by holding parse context in record fields instead of the extmap: ~10% faster on JVM, ~4% on ClojureScript
- Respect `:refer` + `rename` in `:auto-resolve-ns`
- With `:auto-resolve-ns`, qualify syntax-quoted imported classes (e.g. `` `Date `` with `(:import [java.util Date])`) with the full classname
- With `:auto-resolve-ns`, leave method, constructor and dotted syntax-quoted symbols (`` `.toString ``, `` `Bar. ``, `` `foo.bar ``) as-is, matching Clojure

## 1.6.41

- ClojureDart: fix parsing zero literals [#144](https://github.com/borkdude/edamame/pull/144)
- ClojureDart: make plain readers non-indexing, matching tools.reader [#144](https://github.com/borkdude/edamame/pull/144)
- ClojureDart: add String return hint to source-subs
- ClojureDart: bump ClojureDart and remove empty list metadata workaround

## 1.6.40

- Add [ClojureDart](https://github.com/tensegritics/ClojureDart) support
- With `:auto-resolve-ns`, qualify bare syntax-quoted symbols (e.g. `` `foo ``) with the current namespace, matching Clojure

## 1.5.39

- Check if object is iobj before attaching metadata [#141](https://github.com/borkdude/edamame/issues/141) [#142](https://github.com/borkdude/edamame/pull/142)

## 1.5.38

- `parse-ns-form`: include `:use` and `:require-macros` in `:requires`

## 1.5.37 (2025-12-05)

- Minor: leave out `:edamame/read-cond-splicing` when not splicing

## 1.5.36 (2025-12-04)

- Allow `:read-cond` function to override `:edamame/read-cond-splicing` value

## 1.5.35 (2025-11-12)

- The result from `:read-cond` with a function should be spliced. This behavior differs from `:read-cond` + `:preserve` which always returns a reader conditional object which cannot be spliced.

## 1.5.34 (2025-11-11)

- Support function for `:features` option to just select the first feature that occurs

## 1.5.33 (2025-10-28)

- Add ClojureCLR support ([@frenchy64](https://github.com/frenchy64))

## 1.4.32

- Fix [#132](https://github.com/borkdude/edamame/issues/132): Add counterpart to Clojure's `*suppress-read*`: `:suppress-read`

## 1.4.31 (2025-06-25)

- Fix [#124](https://github.com/borkdude/edamame/issues/124): add `:imports` to `parse-ns-form`
- Fix [#125](https://github.com/borkdude/edamame/issues/125): Support `#^:foo` deprecated metadata reader macro ([@NoahTheDuke](https://github.com/NoahTheDuke))
- Fix [#127](https://github.com/borkdude/edamame/issues/127): expose `continue` value that indicates continue-ing parsing ([@NoahTheDuke](https://github.com/NoahTheDuke))
- Fix [#122](https://github.com/borkdude/edamame/issues/122): let `:auto-resolve-ns` affect syntax-quote

## 1.4.30

- [#120](https://github.com/borkdude/edamame/issues/120): fix `:auto-resolve-ns` failing case

## 1.4.29

- [#117](https://github.com/borkdude/edamame/issues/117): throw on triple colon keyword

## 1.4.28

- [#115](https://github.com/borkdude/edamame/issues/115): add location to exception when parsing invalid keyword `:`
- Bump tools.reader
- [#111](https://github.com/borkdude/edamame/issues/111): fix `:source` in `parse-string-all` ([@NoahTheDuke](https://github.com/NoahTheDuke))

## 1.4.27

- Restrict numeric part of new Clojure 1.12 array notation

## 1.4.26

- Support new `byte/1` array notation

## 1.4.25

- Support new `^[String]` metadata notation which desugars into `^{:param-tags [String]}`

## 1.4.24 (2024-01-30)

- Add `:map` and `:set` options to coerce map/set literals into customizable data structures, for example, an ordered collections to preserve key order.

``` clojure
(require '[edamame.core :as e])
(require '[flatland.ordered.map :as m])
(e/parse-string "{:a 1}" {:map m/ordered-map}) ;;=> #ordered/map ([:a 1])
(require '[clojure.data.json :as j])
(j/write-str (e/parse-string "{:a 1 :b 2 :c 3 :d 4 :e 5 :f 6 :g 7 :h 8 :i 9 :j 10 :k 11 :l 12}" {:map m/ordered-map}))
;;=> "{\"a\":1,\"b\":2,\"c\":3,\"d\":4,\"e\":5,\"f\":6,\"g\":7,\"h\":8,\"i\":9,\"j\":10,\"k\":11,\"l\":12}"
```

## 1.3.23

- Fix [#103](https://github.com/borkdude/edamame/issues/103): infinite loop with reader conditional expression

## 1.3.22

- Add stricter checks for whitespace in parsing namespaced maps

## 1.3.21

- Allow whitespace between `:` and `{` when reading namespaced map

## 1.3.20

- Add `:uneval` option to preserve `#_` expressions combined with next value
- Fix transient issue

## 1.2.19

- Fall back to `:auto-resolve` when `:auto-resolve-ns` can't find alias

## 1.2.18

- Add `:auto-resolve-ns` option. See [docs](https://github.com/borkdude/edamame#auto-resolve-ns).
- Add `parse-ns-form` helper function which returns map of data from ns form.

## 1.1.17

- Add `parse-next+string` for reading next value + the read string (analog to `read+string` in Clojure)

## 1.0.16

- Fix [#93](https://github.com/borkdude/edamame/issues/93): read-cond assumes `LineNumberingIndexReader`
- Optimization: reset source logging buffer when reading source

## 1.0.0

- Fix [#76](https://github.com/borkdude/edamame/issues/76): nested fn literals not allowed

## 0.0.19

- Improve error message when reading invalid symbol

## 0.0.18

- Small performance improvement

## 0.0.17

- Fix bug introduced in 0.0.16 by change in issue [#86](https://github.com/borkdude/edamame/issues/86)

## 0.0.16

- Support reading with `PushbackReader` which is not an indexing reader [#86](https://github.com/borkdude/edamame/issues/86)

## 0.0.15

- Fix reading of `##Inf` with `clojure.lang.LineNumberingPushbackReader` [#85](https://github.com/borkdude/edamame/issues/85)

## 0.0.14

- `1@2` should be parsed as `1 (clojure.core/deref 2)`

## 0.0.13

- `foo@bar` should be parsed as `foo (clojure.core/deref bar)` [#83](https://github.com/borkdude/edamame/issues/83)

## 0.0.12

- Revert [#70](https://github.com/borkdude/edamame/issues/70), instead return `cljs.tagged-literals/JSValue` object which should
  be evaluated manually.

## 0.0.11

- Expose expected delimiter as public data in exception [#81](https://github.com/borkdude/edamame/issues/81)
- Return array-based map when c <= 16 [#78](https://github.com/borkdude/edamame/issues/78)
- `:end-location` option [#75](https://github.com/borkdude/edamame/issues/75)
- Auto-resolved map fails for current ns [#74](https://github.com/borkdude/edamame/issues/74)
- `location?` predicate [#72](https://github.com/borkdude/edamame/issues/72)
- Handle whitespace after reader conditional splice [#71](https://github.com/borkdude/edamame/issues/71)
- Fix parsing of trailing uneval in reader conditional [#65](https://github.com/borkdude/edamame/issues/65)
- Return JS array when using #js [1 2 3] [#70](https://github.com/borkdude/edamame/issues/70)
- Expose `iobj?` fn
- Upgrade to tools.reader `1.3.4`
- Support capturing source string [#67](https://github.com/borkdude/edamame/issues/67)
- Expose parse-next [#5](https://github.com/borkdude/edamame/issues/5)
- Allow value for `:readers` to be a map or a function
- Throw EOF while reading with single quote [#61](https://github.com/borkdude/edamame/issues/61)
- Fix issue with stack depth and comment parsing
- preserve metadata by allowing postprocess function [#52](https://github.com/borkdude/edamame/issues/52)
- Support parsing Clojure code in tagged literals [#50](https://github.com/borkdude/edamame/issues/50)
- Preserve metadata on anonymous function body
- allow function in `:read-cond` [#47](https://github.com/borkdude/edamame/issues/47)
- fully qualify unquote
- fix line numbers when using shebang [#48](https://github.com/borkdude/edamame/issues/48)

## Breaking changes

### 0.0.12

- Revert [#70](https://github.com/borkdude/edamame/issues/70), instead return `cljs.tagged-literals/JSValue` object which should
  be evaluated manually.

### 0.0.10

- Function literals now expand into a call to `fn*` instead of `fn`

### 0.0.8

- Options to tools.reader, like `:readers` for passing reader tag functions, now
have to be passed as `:tools.reader/opts` in the options.
- The `:dispatch` option has been deprecated. It still works in 0.0.8 but is now undocumented and planned to be removed in a future version.
