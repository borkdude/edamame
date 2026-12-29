(ns edamame.core-test
  (:require
   #?@(:cljd [] :clj [[cljs.tagged-literals :as cljs-tags]])
   #?@(:cljd [] :clj [[clojure.java.io :as io]])
   #?(:cljr [clojure.clr.io :as io])
   #?@(:cljd [] :clj [[clojure.tools.reader :as tr]])
   #?@(:cljd [] :clj [[flatland.ordered.map :as omap]])
   #?@(:cljd [] :clj [[flatland.ordered.set :as oset]])
   #?(:cljs [cljs.tagged-literals :refer [JSValue]])
   #?(:cljs [goog.object :as gobj])
   [borkdude.deflet :refer [deflet]]
   [clojure.string :as str]
   [clojure.test :as t :refer [deftest is testing]]
   [edamame.core :as e]
   #?@(:cljd [[edamame.impl.cljd-reader-types :as cljd-rt]] :default [])
   #?(:cljd [edamame.test-utils.macros :refer [thrown-with-data?]]
      :default [edamame.test-utils])))

#?(:cljs (def Exception js/Error))

(deftest foo
  (is (thrown-with-data?
       #"The map literal starting with :a contains 3 form\(s\). Map literals must contain an even number of forms."
       {:row 1
        :col 1}
       (e/parse-string "{:a :b :c}"))))

(deftest parser-test
  (is (= "foo" (e/parse-string "\"foo\"")))
  (is (= 'foo (e/parse-string "foo")))

  (is (= :foo (e/parse-string ":foo")))
  (is (= :foo/bar (e/parse-string ":foo/bar")))
  (is (= '(1 2 3) (e/parse-string "(1 2 3)")))
  (is ((every-pred vector? #(= [1 2 3] %)) (e/parse-string "[1 2 3]")))
  (is (= #{1 2 3} (e/parse-string "#{1 2 3}")))
  (is (thrown-with-data?
       #"Set literal contains duplicate key: 1"
       {:row 1
        :col 2}
       (e/parse-string "#{1 1}")))
  (is (thrown-with-data?
       #"Set literal contains duplicate key: 1"
       {:row 1
        :col 2}
       (e/parse-string "#{1 1}")))
  (is (= {:a 1 :b 2} (e/parse-string "{:a 1 :b 2}")))
  (is (thrown-with-data?
       #"The map literal starting with :a contains 3 form\(s\). Map literals must contain an even number of forms."
       {:row 1
        :col 1}
       (e/parse-string "{:a :b :c}")))
  (is (thrown-with-data?
       #"Map literal contains duplicate key: :a"
       {:row 1
        :col 1}
       (e/parse-string "{:a :b :a :c}")))
  (testing "edamame can parse the empty map"
    (is (= {} (e/parse-string "{}"))))
  (is (= {:row 1 :col 2, :end-row 1, :end-col 13}
         (meta (first (e/parse-string "[{:a 1 :b 2}]")))))
  (is (= {:foo true :row 1 :col 1, :end-row 1, :end-col 18}
         (meta (e/parse-string "^:foo {:a 1 :b 2}"))))
  (let [p (e/parse-string ";; foo\n{:a 1}")]
    (is (= {:a 1} p))
    (is (= {:row 2 :col 1 :end-row 2, :end-col 7} (meta p))))
  (is (= '(deref foo) (e/parse-string "@foo" {:dispatch {\@ (fn [val]
                                                              (list 'deref val))}})))
  (is (= '(defn foo []) (e/parse-string "(defn foo [])")))
  (let [foo-sym (second (e/parse-string "(defn foo [])"))]
    (is (= {:row 1 :col 7 :end-row 1, :end-col 10} (meta foo-sym))))
  (is (= '(do (+ 1 2 3)) (e/parse-string "(do (+ 1 2 3)\n)")))
  (is (= "[1 2 3]" (e/parse-string "#foo/bar [1 2 3]" {:readers {'foo/bar str}})))
  (is (= [1 2 3] (e/parse-string-all "1 2 3")))
  (is (= '({:row 1, :col 1, :end-row 1, :end-col 23}
           {:row 1, :col 5, :end-row 1, :end-col 22}
           {:row 1, :col 9, :end-row 1, :end-col 21}
           {:row 1, :col 13, :end-row 1, :end-col 20}
           {:row 1, :col 14, :end-row 1, :end-col 15}
           {:row 1, :col 16, :end-row 1, :end-col 17}
           {:row 1, :col 18, :end-row 1, :end-col 19})
         (->>
          "{:a {:b {:c [a b c]}}}"
          e/parse-string
          (tree-seq coll? #(if (map? %) (vals %) %))
          (map meta))))
  (is (= '(slurp "foo") (e/parse-string "#=(slurp \"foo\")"
                                        {:dispatch
                                         {\# {\= identity}}})))
  (testing "read syntax-quote, unquote and unquote splicing"
    (let [opts {:dispatch
                {\` (fn [expr] (list 'syntax-quote expr))
                 \~ {:default (fn [expr] (list 'unquote expr))
                     \@ (fn [expr] (list 'unquote-splice expr))}
                 \@ (fn [expr] (list 'deref expr))}}]
      (is (= '(syntax-quote (list (unquote x) (unquote-splice [x x])))
             (e/parse-string "`(list ~x ~@[x x])"
                             opts)))
      (is (= '(syntax-quote (list (unquote x) (unquote (deref (atom nil)))))
             (e/parse-string "`(list ~x ~ @(atom nil))"
                             opts)))))
  (testing "uneval"
    (is (= '[1 2 3] (e/parse-string "(1 2 3 #_4)")))
    (is (= [1 2] (e/parse-string-all "#_(+ 1 2 3) 1 2"))))
  (testing "unmatched delimiter"
    (is (thrown-with-msg? #?(:clj clojure.lang.ExceptionInfo :cljs ExceptionInfo :cljd cljd.core/ExceptionInfo :cljr clojure.lang.ExceptionInfo) #"expected: ]"
                          (e/parse-string "[}")))
    (is (thrown-with-msg? #?(:clj clojure.lang.ExceptionInfo :cljs ExceptionInfo :cljd cljd.core/ExceptionInfo :cljr clojure.lang.ExceptionInfo) #"expected ]"
                          (e/parse-string "  [   ")))
    (is (thrown-with-data?
         #"Unmatched delimiter: \]"
         {:row 1 :col 3}
         (e/parse-string "  ]   "))))
  (testing "many consecutive comments"
    (is (= [] (e/parse-string-all (str/join "\n" (repeat 10000 ";;")))))))

(deftest unmatched-delimiter-reading-test
  (doseq [s {" (" " )" " {" " }" " [" " ]"}]
    (is (thrown-with-data? #"EOF while reading"
                           {:edamame/expected-delimiter (str/trim (str (second s)))
                            :edamame/opened-delimiter (str/trim (str (first s)))
                            :edamame/opened-delimiter-loc {:row 1 :col 2}}
                           (e/parse-string (str (first s))))))
  (is (thrown-with-data? #"Unmatched delimiter"
                         {:edamame/expected-delimiter "}"
                          :edamame/opened-delimiter "{"}
                         (e/parse-string "
{
 :x (
     { ;; offending error
     {:a 1}
     )
 }")))
  (is (thrown-with-msg? #?(:clj clojure.lang.ExceptionInfo :cljs ExceptionInfo :cljd cljd.core/ExceptionInfo :cljr clojure.lang.ExceptionInfo)
                        #"EOF while reading"
                        (e/parse-string "'" {:quote true})))
  (is (thrown-with-msg? #?(:clj clojure.lang.ExceptionInfo :cljs ExceptionInfo :cljd cljd.core/ExceptionInfo :cljr clojure.lang.ExceptionInfo)
                        #"EOF while reading"
                        (e/parse-string "#'" {:var true}))))

(deftest eof-after-reader-macro-test
  (testing "a reader macro at the end of input throws an EOF error"
    (doseq [s ["@" "`" "~" "~@" "^:foo" "#^:foo" "#=" "#foo" "#?" "#?(" "#:foo"]]
      (is (thrown-with-msg? #?(:clj clojure.lang.ExceptionInfo :cljs ExceptionInfo :cljd cljd.core/ExceptionInfo :cljr clojure.lang.ExceptionInfo)
                            #"EOF while reading"
                            (e/parse-string s {:all true :read-cond :allow :readers {'foo identity}}))
          s)))
  (testing "a reader conditional at the end of input throws an EOF error when preserved or passed to a function"
    (doseq [opt [:preserve identity]]
      (is (thrown-with-msg? #?(:clj clojure.lang.ExceptionInfo :cljs ExceptionInfo :cljd cljd.core/ExceptionInfo :cljr clojure.lang.ExceptionInfo)
                            #"EOF while reading"
                            (e/parse-string "#?" {:read-cond opt}))))))

(deftest eof-ex-data-test
  (let [ex-kind (fn [s]
                  (try (e/parse-string s {:all true :read-cond :allow :features #{:clj}})
                       (catch #?(:clj Exception :cljs :default :cljd cljd.core/ExceptionInfo :cljr Exception) e
                         (:ex-kind (ex-data e)))))]
    (testing "errors at the end of input have :ex-kind :eof"
      (doseq [s ["(" "[1" "{:a" "#{1" "\"a" "#\"a" "#\"\\" "#" "'" "#?" "#?(" "#?(:clj 1"]]
        (is (= :eof (ex-kind s)) s)))
    (testing "other errors do not have :ex-kind"
      (doseq [s [")" "(]" "{:a}"]]
        (is (nil? (ex-kind s)) s)))))

(deftest fix-expression-test
  (let [incomplete "{:a (let [x 5"
        fix-expression (fn fix-expression [expr]
                         (try (when (e/parse-string expr)
                                expr)
                              (catch #?(:clj clojure.lang.ExceptionInfo :cljs :default :cljd cljd.core/ExceptionInfo :cljr clojure.lang.ExceptionInfo) e
                                (if-let [expected-delimiter (:edamame/expected-delimiter (ex-data e))]
                                  (fix-expression (str expr expected-delimiter))
                                  (throw e)))))]
    (is (= "{:a (let [x 5])}" (fix-expression incomplete)))))

(deftest reader-conditional-test
  (testing "reader conditional processing"
    (is (thrown-with-msg? #?(:clj clojure.lang.ExceptionInfo :cljs ExceptionInfo :cljd cljd.core/ExceptionInfo :cljr clojure.lang.ExceptionInfo)
                          #"allow"
                          (e/parse-string "#?(:clj 1)")))
    (is (= [1 2 3 5] (e/parse-string "[1 2 #?(:bb 3 :clj 4) 5]" {:features #{:bb}
                                                                 :read-cond :allow})))
    (is (= [1 2 4 5] (e/parse-string "[1 2 #?(:clj 3 :default 4) 5]" {:features #{:bb}
                                                                      :read-cond :allow})))
    (is (= [1 2 3 5] (e/parse-string "[1 2 #?(:bb 3 :default 4) 5]" {:features #{:bb}
                                                                     :read-cond :allow})))
    (is (= [1 2 4 5] (e/parse-string "[1 2 #?(:default 4 :bb 3) 5]" {:features #{:bb}
                                                                     :read-cond :allow})))
    (is (= [1 2 4 5] (e/parse-string "[1 2 #?(:bb 3 :default 4) 5]" {:features #{:clj}
                                                                     :read-cond :allow})))
    (is (= [1 2 4 5] (e/parse-string "[1 2 #?(:default 4 :bb 3) 5]" {:features #{:clj}
                                                                     :read-cond :allow})))
    (is (= "[1 2 #?@(:bb 3 :clj 4) 5]" (pr-str (e/parse-string "[1 2 #?@(:bb 3 :clj 4) 5]" {:features #{:bb}
                                                                                            :read-cond :preserve}))))
    (testing "don't crash on unknown reader tag in irrelevant branch"
      (is (= [1 2] (e/parse-string "[1 2 #?@(:cljs [1 2 3] :cljx #foo/bar 1)]"
                                   {:features #{:bb}
                                    :read-cond :allow}))))
    (is (= [1 2 3 4 5] (e/parse-string-all "1 2 #?(:clj 4 :bb 3) #?(:clj 5 :default 4) 5"
                                           {:features #{:bb}
                                            :read-cond :allow})))
    (is (= {:a :b} (e/parse-string "{#?@(:bb [:a :b])}"
                                   {:features #{:bb}
                                    :read-cond :allow})))
    (is (= {} (e/parse-string "{#?@(:bb [:a :b])}"
                              {:features #{:clj}
                               :read-cond :allow})))
    (testing "whitespace issues"
      (is (= 2 (e/parse-string "#? (:bb 1 :clj 2 \n )"
                               {:features #{:clj}
                                :read-cond :allow})))
      (is (= 2 (e/parse-string "#?( :bb 1 :clj 2 \n )"
                               {:features #{:clj}
                                :read-cond :allow})))
      (is (= 2 (e/parse-string "#?(:bb 1 :clj 2 \n )"
                               {:features #{:clj}
                                :read-cond :allow}))))
    (testing "function opt"
      (let [res (e/parse-string "#?(:bb 1 :clj 2 \n )"
                                {:read-cond identity})]
        (is (= '(:bb 1 :clj 2) res))
        (is (= {:row 1, :col 1, :end-row 2, :end-col 3}
               (meta res))))
      (let [res (e/parse-string "#?@(:bb 1 :clj 2 \n )"
                                {:read-cond identity})]
        (is (= '(:bb 1 :clj 2) res))
        (is (= {:row 1, :col 1, :end-row 2, :end-col 3, :edamame/read-cond-splicing true}
               (meta res))))
      (let [read-cond-handler (fn [v]
                                (let [splice? (:edamame/read-cond-splicing (meta v))
                                      v (second v)
                                      v (if splice? v [v])]
                                  (with-meta v {:edamame/read-cond-splicing true})))
            res (e/parse-string "[#?(:bb 1 :clj 2 \n ) #?@(:bb [1])]"
                                {:read-cond read-cond-handler})]
        (is (= [1 1] res)))
      (testing "in map"
        (is (= {:clj ["Clojure" true], :cljs ["ClojureScript" true]}
               (e/parse-string
                "{#?@(:clj [\"Clojure\" true] :cljs [\"ClojureScript\" true])}"
                {:read-cond identity})))
        (is (= {"Clojure" true}
               (e/parse-string
                "{#?@(:clj [\"Clojure\" true] :cljs [\"ClojureScript\" true])}"
                {:read-cond second})))))
    (testing "trailing uneval"
      (is (= 1 (e/parse-string "#?(#_(+ 1 2 3) :clj 2 #_112 :bb 1 #_112 )" {:read-cond true
                                                                            :features #{:bb}}))))
    (testing "EOF"
      (is (thrown-with-data? #"EOF while reading"
                             {:edamame/expected-delimiter ")"
                              :edamame/opened-delimiter "("}
                             (e/parse-string "#?(#_(+ 1 2 3) :clj 2 #_112 :bb 1 #_112 " {:read-cond true
                                                                                         :features #{:bb}}))))
    (testing "whitespace after splice"
      (is (= '(+ 1 2 3) (e/parse-string "(+ #?@
 (:clj
   [1 2 3]))" {:read-cond true
               :features #{:clj}}))))
    (is (thrown-with-msg? #?(:cljd cljd.core/ExceptionInfo :default Exception) #"keyword"
                          (e/parse-string "#?(:clj 1 2 :bb 3)"
                                          {:read-cond true
                                           :features #{:bb}})))
    (let [features #{:clj}]
      (is (= [1 3]
             (e/parse-string "[1 #?(:cljs 2) 3]"
                             {:features #{:clj}
                              :read-cond
                              (fn read-cond [obj]
                                (let [pairs (partition 2 obj)]
                                  (loop [pairs pairs]
                                    (if (seq pairs)
                                      (let [[k v] (first pairs)]
                                        (if (or (contains? features k)
                                                (= :default k))
                                          v
                                          (recur (next pairs))))
                                      e/continue))))})))
      (is (= [1 3]
             (e/parse-string "[1 #?@(:cljs [2]) 3]"
                             {:features #{:clj}
                              :read-cond
                              (fn read-cond [obj]
                                (let [pairs (partition 2 obj)]
                                  (loop [pairs pairs]
                                    (if (seq pairs)
                                      (let [[k v] (first pairs)]
                                        (if (or (contains? features k)
                                                (= :default k))
                                          v
                                          (recur (next pairs))))
                                      e/continue))))}))))
    (is (= 1 (e/parse-string "#?(:dude 1 :cljs 2 :clj 3)"
                             {:read-cond :allow :features (constantly true)})))))

(deftest regex-test
  (is (re-find (e/parse-string "#\"foo\"" {:dispatch {\# {\" re-pattern}}}) "foo"))
  (is (= "1" (re-find (e/parse-string "#\"\\d\"" {:dispatch {\# {\" re-pattern}}}) "aaa1aaa"))))

(deftest var-test
  (is (= 'foo (e/parse-string "#'foo"
                              {:dispatch
                               {\# {\' identity}}}))))

(deftest quote-test
  (is (= '(quote foo) (e/parse-string "'foo" {:dispatch {\' (fn [val]
                                                              (list 'quote val))}})))
  (is (= (symbol "'") (e/parse-string "'")))
  (is (= (symbol "'foo") (e/parse-string "'foo"))))

(deftest fn-test
  #?(:clj (is (= 'fn*
                 (first (e/parse-string "#(inc 1 2 %)"
                                        {:dispatch
                                         {\# {\( (fn [expr]
                                                   (read-string (str "#" expr)))}}})))))
  (is (= '(fn* [%1#] (inc %1# %1#))
         (e/parse-string "#(inc %1 %)"
                         {:fn true})))
  (is (= '(fn* [%1# %2# %3# & %&#] (apply + %1# %1# %3# %&#))
         (e/parse-string "#(apply + % %1 %3 %&)"
                         {:fn true})))
  (is (= '(fn* [%1# %2# %3# & %&#] (apply + %1# %1# %3# %&#))
         (e/parse-string "#(apply + % %1 %3 %&)"
                         {:all true})))
  (testing "reading a function literal is deterministic"
    (is (= (e/parse-string "#(apply + % %1 %&)" {:all true})
           (e/parse-string "#(apply + % %1 %&)" {:all true}))))
  (testing "params of a function literal auto-gensym in a syntax quote"
    (let [parsed (pr-str (e/parse-string
                          "`#(apply + % %1 %&)"
                          {:all true
                           :syntax-quote
                           {:resolve-symbol #(symbol "user" (name %))}}))]
      ;; like Clojure: the params the reader generates carry a trailing #,
      ;; so they auto-gensym instead of resolving as free symbols
      (is (str/includes? parsed "__auto__"))
      (is (not (str/includes? parsed "user/%")))
      (is (str/includes? parsed "(quote user/apply)"))))
  (testing "a % symbol the reader did not generate still resolves"
    (let [opts {:all true
                :syntax-quote {:resolve-symbol #(symbol "user" (name %))}}]
      (is (str/includes? (pr-str (e/parse-string "`(%1 1)" opts)) "user/%1"))
      (is (str/includes? (pr-str (e/parse-string "`(%& 1)" opts)) "user/%&"))))
  (testing "an unquoted function literal is not gensymed"
    (let [opts {:all true
                :syntax-quote {:resolve-symbol #(symbol "user" (name %))}}]
      (is (str/includes? (pr-str (e/parse-string "`(foo ~#(inc %))" opts))
                         "%1#"))))
  (is (thrown-with-msg? #?(:clj Exception :cljs js/Error :cljd cljd.core/ExceptionInfo :cljr Exception)
                        #"Nested" (e/parse-string "(#(+ (#(inc %) 2)) 3)"
                                                  {:all true})))
  (let [[_fn _args expr] (e/parse-string "#(+ (/ 1 %))"
                                         {:all true})]
    (is (= {:row 1, :col 2, :end-row 1, :end-col 13} (meta expr)))
    (is (= {:row 1, :col 3, :end-row 1, :end-col 4} (meta (first expr))))
    (is (= {:row 1, :col 5, :end-row 1, :end-col 12} (meta (second expr))))))

(deftest location-test
  (is (= '({:row 1, :col 13, :end-row 1, :end-col 17})
         (map meta (e/parse-string "[#_#_ ar gu ment]")))))

(deftest meta-test
  (is (:foo (meta (e/parse-string "^:foo [1 2 3]" {:all true}))))
  (is (:foo (meta (e/parse-string "#^:foo [1 2 3]" {:all true}))))
  (is (= '{:row 1, :col 1, :end-row 1, :end-col 34, :arglists (quote ([& items]))}
         (meta (e/parse-string "^{:arglists '([& items])} [1 2 3]" {:all true})))))

(deftest auto-resolve
  (is (= '[:user/foo :clojure.string/foo]
         (e/parse-string "[::foo ::str/foo]" {:auto-resolve '{:current user str clojure.string}}))))

#?(:cljs
   (do (def fs (js/require "fs"))
       (def readFileSync (gobj/get fs "readFileSync"))
       (def path (js/require "path"))
       (def join (gobj/get path "join"))))

(def core-expr-count (atom 0))

#?(:cljd nil :default
(defn core-read-test
  "Extracted so we can run this in the profiler"
  []
  (time
   (e/parse-string-all #?(:clj (str/join "\n"
                                         (repeat 10 (slurp (io/file "test-resources" "clojure" "core.clj"))))
                          :cljs (str (readFileSync (join "test-resources" "clojure" "core.clj")))
                          :cljr (str/join "\n"
                                          (repeat 10 (slurp "test-resources/clojure/core.clj"))))
                       {:all true
                        :row-key :line
                        :col-key :column
                        :end-location false
                        :location? seq?
                        :auto-resolve '{:current clojure.core}}))))

#?(:cljd nil :clj (defn pbr-test
          "Extracted so we can run this in the profiler"
          [indexing?]
          (with-open [rdr (java.io.PushbackReader. (io/reader (io/file "test-resources" "clojure" "core.clj")))]
            (let [rdr (if indexing?
                        (clojure.lang.LineNumberingPushbackReader. rdr)
                        rdr)
                  opts (e/normalize-opts {:all true
                                          :row-key :line
                                          :col-key :column
                                          :location? seq?
                                          :end-location false
                                          :auto-resolve '{:current clojure.core}})]
              (is (= @core-expr-count (count (take-while #(not= :edamame.core/eof %)
                                                         (repeatedly #(e/parse-next rdr opts))))))))))

#?(:cljd nil :default
(deftest parse-clojure-core
  (is
   (nil?
    (dotimes [_ 1]
      (reset! core-expr-count
              (/ (count (core-read-test))
                 10)))))
  #?(:clj (testing "with pushback reader only"
            (println "PBR - Edamame reader:")
            (time (dotimes [_ 20]
                    (pbr-test false)))
            (println "PBR - LispReader:")
            (time (dotimes [_ 20]
                    (with-open [rdr (java.io.PushbackReader. (io/reader (io/file "test-resources" "clojure" "core.clj")))]
                      (is (= @core-expr-count (count (take-while #(not= :edamame.core/eof %)
                                                                 (repeatedly #(read {:eof :edamame.core/eof} rdr)))))))))
            (println "PBR - tools.reader:")
            (time (dotimes [_ 20]
                    (with-open [rdr (java.io.PushbackReader. (io/reader (io/file "test-resources" "clojure" "core.clj")))]
                      (is (= @core-expr-count (count (take-while #(not= :edamame.core/eof %)
                                                                 (repeatedly #(tr/read {:eof :edamame.core/eof} rdr)))))))))))

  #?(:clj (testing "With IndexingPushbackReader"
            (println "IPBR - Edamame reader:")
            (time (dotimes [_ 20]
                    (pbr-test true)))
            (println "IPBR - LispReader:")
            (time (dotimes [_ 20]
                    (with-open [rdr (clojure.lang.LineNumberingPushbackReader. (java.io.PushbackReader. (io/reader (io/file "test-resources" "clojure" "core.clj"))))]
                      (is (= @core-expr-count (count (take-while #(not= :edamame.core/eof %)
                                                                 (repeatedly #(read {:eof :edamame.core/eof} rdr)))))))))
            (println "IPBR - tools.reader:")
            (time (dotimes [_ 20]
                    (with-open [rdr (clojure.lang.LineNumberingPushbackReader. (java.io.PushbackReader. (io/reader (io/file "test-resources" "clojure" "core.clj"))))]
                      (is (= @core-expr-count (count (take-while #(not= :edamame.core/eof %)
                                                                 (repeatedly #(tr/read {:eof :edamame.core/eof} rdr)))))))))))
  (is (nil? (dotimes [_ 1]
              (reset! core-expr-count (count (e/parse-string-all #?(:clj (slurp (io/file "test-resources" "clojure" "core.cljs"))
                                                                    :cljs (str (readFileSync (join "test-resources" "clojure" "core.cljs")))
                                                                    :cljr (slurp "test-resources/clojure/core.cljs"))
                                                                 {:all true
                                                                  :row-key :line
                                                                  :col-key :column
                                                                  :auto-resolve '{:current cljs.core}
                                                                  :end-location false
                                                                  :location? seq?
                                                                  #?@(:clj [:readers cljs-tags/*cljs-data-readers*]
                                                                      :cljr [:readers {'js (fn [x] (list 'js x))}])}))))))
  #?(:clj (testing "with pushback reader only"
            (println "Edamame reader:")
            (time (dotimes [_ 10]
                    (with-open [rdr (java.io.PushbackReader. (io/reader (io/file "test-resources" "clojure" "core.cljs")))]
                      (let [opts (e/normalize-opts {:all true
                                                    :row-key :line
                                                    :col-key :column
                                                    :auto-resolve '{:current cljs.core}
                                                    :end-location false
                                                    :readers cljs-tags/*cljs-data-readers*})]
                        (is (= @core-expr-count (count (take-while #(not= :edamame.core/eof %)
                                                                   (repeatedly #(e/parse-next rdr opts))))))))))))))

(deftest readers-test
  (is (= '(foo [1 2 3]) (e/parse-string "#foo [1 2 3]" {:readers {'foo (fn [v] (list 'foo v))}})))
  (is (= '(foo @(atom 1)) (e/parse-string "#foo @(atom 1)" {:readers {'foo (fn [v] (list 'foo v))}
                                                            :all true})))
  (is (= [1 2 3] (e/parse-string "#foo [1 2 3]" {:readers (constantly identity)})))
  (is (= '(js [1 2 3]) (e/parse-string "#js [1 2 3]" {:readers {'js (fn [v] (list 'js v))}})))
  #?(:cljs (let [obj (e/parse-string "#js [1 2 3]")]
             (is (instance? JSValue obj))
             (is (= [1 2 3] (.-val obj))))))

(deftest namespaced-map-test
  (is (= #:foo{:a 1} (e/parse-string "#:foo{:a 1}")))
  (is (= {:bar/dude 1, :foo.foo/a 1}
         (e/parse-string "#::foo{:a 1 :bar/dude 1}" '{:auto-resolve {foo foo.foo}})
         (e/parse-string "#::foo {:a 1 :bar/dude 1}" '{:auto-resolve {foo foo.foo}})))
  (is (thrown-with-msg?
       #?(:cljd cljd.core/ExceptionInfo :default Exception) #"Namespaced map must specify a namespace"
       (e/parse-string "#:: foo{:a 1 :bar/dude 1}" '{:auto-resolve {foo foo.foo}})))
  (is (= #:foo{:a 1} (e/parse-string "#::{:a 1}" '{:auto-resolve {:current foo}})))
  (is (= #:foo{:a 1} (e/parse-string "#:: {:a 1}" '{:auto-resolve {:current foo}})))
  (is (thrown-with-msg?
       #?(:cljd cljd.core/ExceptionInfo :default Exception) #"Namespaced map must specify a namespace"
       (e/parse-string "#: :{:a 1}" '{:auto-resolve {:current foo}}))))

(deftest exception-test
  (let [d (try (e/parse-string-all "())")
               (catch #?(:clj clojure.lang.ExceptionInfo :cljs js/Error :cljd cljd.core/ExceptionInfo :cljr clojure.lang.ExceptionInfo) e
                 (ex-data e)))]
    (is (= :edamame/error (:type d)))
    (is (= 1 (:row d)))
    (is (= 3 (:col d)))))

(deftest syntax-quote-test
  ;; NOTE: most of the syntax quote functionality is tested in sci
  (let [auto-gensyms (re-seq #"x__\d+__auto__"
                             (str (e/parse-string "`(let [x# 1] `~x#)" {:syntax-quote true})))]
    (is (= 2 (count auto-gensyms)))
    (is (= 1 (count (distinct auto-gensyms)))))
  (is (= '(quote user/x)
         (e/parse-string "`x" {:syntax-quote {:resolve-symbol
                                              (fn [sym]
                                                (symbol "user" (str sym)))}}))))

(deftest unquote-test
  (is (= '(clojure.core/unquote x)
         (e/parse-string "~x" {:syntax-quote true})))
  (is (= '(clojure.core/unquote x)
         (e/parse-string "~x" {:syntax-quote true
                               :unquote true})))
  (is (= '(uq x)
         (e/parse-string "~x" {:syntax-quote true
                               :unquote #(list 'uq %)})))
  (is (= '(do (uq x))
         (e/parse-string "(do ~x)" {:syntax-quote true
                                    :unquote #(list 'uq %)}))))

(deftest unquote-splicing-test
  (is (= '(clojure.core/unquote-splicing x)
         (e/parse-string "~@x" {:syntax-quote true})))
  (is (= '(clojure.core/unquote-splicing x)
         (e/parse-string "~@x" {:syntax-quote true
                                :unquote-splicing true})))
  (is (= '(uqs x)
         (e/parse-string "~@x" {:syntax-quote true
                                :unquote-splicing #(list 'uqs %)})))
  (is (= '(do (uqs x))
         (e/parse-string "(do ~@x)" {:syntax-quote true
                                     :unquote-splicing #(list 'uqs %)}))))

(deftest edge-cases-test
  (is (= '(quote x) (e/parse-string "' x" {:quote true})))
  (is (thrown-with-msg? #?(:clj Exception :cljs js/Error :cljd cljd.core/ExceptionInfo :cljr Exception)
                        #?(:cljd #"[Ii]nvalid token" :default #"(?i)invalid token")
                        (e/parse-string ": x")))
  (testing "#40"
    (is (= :nil (e/parse-string ":nil")))
    (is (= :123 (e/parse-string ":123")))
    (is (= :false (e/parse-string ":false"))))
  (testing "#43"
    (is (= :5K (e/parse-string ":5K")))))

(deftest preserve-meta-test
  (is (:foo (meta (e/parse-string "^:foo []"))))
  (let [with-meta-val (e/parse-string "`^:foo []" {:syntax-quote true})]
    #?(:clj (is (:foo (meta (eval with-meta-val))))
       :cljs (is (= `with-meta (first with-meta-val))))))

(deftest shebang-test
  (let [m (e/parse-string "#!/usr/bin/env bash\n{:a 1}")]
    (is (= {:a 1} m))
    (is (= 2 (:row (meta m))))))

(defrecord Wrapper [obj loc])

(defn iobj? [x]
  #?(:clj (instance? clojure.lang.IObj x)
     :cljs (satisfies? IWithMeta x)
     :cljd (satisfies? IWithMeta x)
     :cljr (instance? clojure.lang.IObj x)))

(deftest postprocess-test
  (is (= [(->Wrapper 1 {:row 1, :col 2, :end-row 1, :end-col 3})]
         (e/parse-string "[1]" {:postprocess
                                (fn [{:keys [:obj :loc]}]
                                  (if (iobj? obj)
                                    (vary-meta obj merge loc)
                                    (->Wrapper obj loc)))})))
  (let [p-fn (fn [{:keys [obj]}]
               (if (keyword? obj)
                 {:value obj}
                 obj))]
    (is (= {{:value :foo} true}
           (meta (e/parse-string "^:foo []" {:postprocess p-fn}))
           (meta (e/parse-string "^{:foo true} []" {:postprocess p-fn}))))))

#?(:cljd nil :clj
   (deftest pushback-reader-test
     (let [v (e/parse-next
              (java.io.PushbackReader. (java.io.StringReader. "(+ 1 2 3)")))]
       (is (= '(+ 1 2 3)
              v))
       (is (not (meta v))))
     (let [v (e/parse-next
              (clojure.lang.LineNumberingPushbackReader. (java.io.StringReader. "(+ 1 2 3)")))]
       (is (= '(+ 1 2 3)
              v))
       (is (:row (meta v))))
     (is (= ##Inf
            (e/parse-next
             (clojure.lang.LineNumberingPushbackReader. (java.io.StringReader. "##Inf")))))
     (is (= ##-Inf
            (e/parse-next
             (clojure.lang.LineNumberingPushbackReader. (java.io.StringReader. "##-Inf")))))))

#?(:cljs
   (deftest read-symbolic-test
     (is (= [##Inf ##-Inf] (e/parse-string "[##Inf ##-Inf]")))))

(deftest parse-next-test
  (is (= '(fn* [] (+ 1 2 3)) (e/parse-next (e/reader "#(+ 1 2 3)") (e/normalize-opts {:all true})))))

(deftest source-reader-test
  (is (= "#(+ 1 2 3)" (:source (meta (e/parse-next (e/source-reader "#(+ 1 2 3)")
                                                   (e/normalize-opts {:all true :source true}))))))
  (is (= "foo" (:source (meta (first (e/parse-next (e/source-reader "[foo bar]")
                                                   (e/normalize-opts {:all true :source true})))))))
  (is (= "[baz quux]"
         (let [reader (e/source-reader "[foo bar] [baz quux]")
               opts (e/normalize-opts {:all true :source true})]
           (e/parse-next reader opts)
           (:source (meta (e/parse-next
                           reader opts))))))

  (let [reader (e/source-reader "1 [1  2 3] {:a   1}")
        opts (e/normalize-opts {:all true})]
    (is (= [1 "1"] (e/parse-next+string reader opts)))
    (is (= [[1 2 3] "[1  2 3]"] (e/parse-next+string reader opts)))
    (is (= [{:a 1} "{:a   1}"] (e/parse-next+string reader opts))))

  (testing "parse-string"
    (is (= "#(+ 1 2 3)" (:source
                         (meta (e/parse-string "#(+ 1 2 3)"
                                               {:all true :source true}))))))
  (testing "parse-string-all"
    (is (= ["#(+ 1 2 3)"] (map (comp :source meta)
                               (e/parse-string-all "#(+ 1 2 3)"
                                                   {:all true :source true}))))))

(deftest location?-test
  (is (meta (e/parse-string "x")))
  (is (not (meta (e/parse-string "x" {:location? seq?}))))
  (is (meta (e/parse-string "(x)" {:location? seq?}))))

(deftest location-metadata-test
  (testing "start and end of nested forms on several lines"
    (let [v (e/parse-string "[1\n (foo\n  bar)]")]
      (is (= {:row 1 :col 1 :end-row 3 :end-col 8} (meta v)))
      (is (= {:row 2 :col 2 :end-row 3 :end-col 7} (meta (second v))))
      (is (= {:row 3 :col 3 :end-row 3 :end-col 6} (meta (second (second v)))))))
  (testing "custom location keys"
    (is (= {:line 2 :column 3 :end-line 2 :end-column 6}
           (meta (e/parse-string "\n  foo" {:row-key :line :col-key :column
                                            :end-row-key :end-line :end-col-key :end-column})))))
  (testing "end location is omitted when disabled"
    (is (= {:row 1 :col 1} (meta (e/parse-string "(x)" {:end-location false})))))
  (testing "location keys must be distinct"
    (is (thrown-with-msg? #?(:clj clojure.lang.ExceptionInfo :cljs ExceptionInfo :cljd cljd.core/ExceptionInfo :cljr clojure.lang.ExceptionInfo) #"distinct"
                          (e/parse-string "(x)" {:row-key :pos :col-key :pos}))))
  (testing "parse-next requires normalized opts"
    (is (thrown-with-msg? #?(:clj clojure.lang.ExceptionInfo :cljs ExceptionInfo :cljd cljd.core/ExceptionInfo :cljr clojure.lang.ExceptionInfo) #"normalize-opts"
                          (e/parse-next (e/reader "(x)") {}))))
  (testing "location is merged with metadata from ^"
    (is (= {:foo true :row 1 :col 1 :end-row 1 :end-col 10}
           (meta (e/parse-string "^:foo (x)")))))
  (testing "location overrides location keys in metadata from ^"
    (is (= {:bar 1 :row 1 :col 1 :end-row 1 :end-col 22}
           (meta (e/parse-string "^{:row 99 :bar 1} (x)")))))
  (testing "a reader tag keeps the location of the tagged form"
    (is (= {:row 2 :col 1 :end-row 2 :end-col 4}
           (meta (e/parse-string "#foo\n(x)" {:readers {'foo identity}})))))
  (testing "a reader tag keeps the source of the tagged form"
    (is (= "(x)"
           (:source (meta (e/parse-string "#foo\n(x)" {:readers {'foo identity} :source true}))))))
  (testing "a reader conditional keeps the location of the selected form"
    (is (= {:row 2 :col 2 :end-row 2 :end-col 5}
           (meta (e/parse-string "#?(:clj\n (x))" {:read-cond :allow :features #{:clj}})))))
  (testing "a reader tag result without metadata gets the location of the tag"
    (is (= {:row 1 :col 1 :end-row 1 :end-col 9}
           (meta (e/parse-string "#foo (x)" {:readers {'foo (fn [_] [1])}})))))
  (testing "metadata includes location and source"
    (is (= [{:source "(x)" :row 1 :col 2 :end-row 1 :end-col 5}
            {:source "y" :row 2 :col 2 :end-row 2 :end-col 3}]
           (map meta (e/parse-next (e/source-reader "[(x) \n y]")
                                   (e/normalize-opts {:source true})))))))

#?(:cljd nil :default
   (deftest array-map-test
     (is (instance? #?(:clj
                       clojure.lang.PersistentArrayMap
                       :cljs
                       PersistentArrayMap
                       :cljr clojure.lang.PersistentArrayMap)
                    (e/parse-string "{:a 1 :b 2}")))
     (testing "a map of 8 entries stays an array map and keeps its key order"
       (let [m (e/parse-string "{:h 1 :g 2 :f 3 :e 4 :d 5 :c 6 :b 7 :a 8}")]
         (is (instance? #?(:clj
                           clojure.lang.PersistentArrayMap
                           :cljs
                           PersistentArrayMap
                           :cljr clojure.lang.PersistentArrayMap)
                        m))
         (is (= [:h :g :f :e :d :c :b :a] (keys m)))))
     (is (instance? #?(:clj
                       clojure.lang.PersistentHashMap
                       :cljs
                       PersistentHashMap
                       :cljr
                       clojure.lang.PersistentHashMap)
                    (e/parse-string "{:a 1 :b 2 :c 3 :d 4 :e 5 :f 6 :g 7 :h 8 :i 9}")))))

(deftest map-literal-duplicate-key-test
  (testing "a duplicate key in an array map, in a map that grows into a hash map, and in a hash map"
    (is (thrown-with-data?
         #"Map literal contains duplicate key: :g"
         {:row 1 :col 1}
         (e/parse-string "{:a 1 :b 2 :c 3 :d 4 :e 5 :f 6 :g 7 :g 8}")))
    (is (thrown-with-data?
         #"Map literal contains duplicate key: :a"
         {:row 1 :col 1}
         (e/parse-string "{:a 1 :b 2 :c 3 :d 4 :e 5 :f 6 :g 7 :h 8 :a 9}")))
    (is (thrown-with-data?
         #"Map literal contains duplicate key: :i"
         {:row 1 :col 1}
         (e/parse-string "{:a 1 :b 2 :c 3 :d 4 :e 5 :f 6 :g 7 :h 8 :i 9 :i 10}"))))
  (testing "nil and false as duplicate keys"
    (is (thrown-with-data?
         #"Map literal contains duplicate key"
         {:row 1 :col 1}
         (e/parse-string "{nil 1 nil 2}")))
    (is (thrown-with-data?
         ;; ClojureCLR prints false as False
         #"Map literal contains duplicate key: [Ff]alse"
         {:row 1 :col 1}
         (e/parse-string "{false 1 false 2}"))))
  (testing "the error points at the start of the map"
    (is (thrown-with-data?
         #"Map literal contains duplicate key: :a"
         {:row 2 :col 2}
         (e/parse-string "[\n {:a 1 :a 2}]"))))
  (testing "keys that look alike but are not equal"
    (is (= {"a" 1 :a 2 'a 3} (e/parse-string "{\"a\" 1 :a 2 a 3}"))))
  #?(:cljd nil
     :clj (testing "equal numbers of different classes are duplicate keys, like in Clojure"
            (is (thrown-with-data?
                 #"Map literal contains duplicate key: 1"
                 {:row 1 :col 1}
                 (e/parse-string "{1 1 1N 2}")))
            (is (= 2 (count (e/parse-string "{1 1 1.0 2}"))))))
  (testing "a map literal with an odd number of forms"
    (is (thrown-with-data?
         #"The map literal starting with :a contains 1 form\(s\)"
         {:row 1 :col 1}
         (e/parse-string "{:a}")))))

(deftest number-test
  (is (number? (e/parse-string "-100"))))

#?(:cljd nil :clj
   (deftest number-like-clojure-test
     (let [read-result (fn [f s]
                         (try (let [v (f s)]
                                ;; raw bits keep the sign of -0.0
                                [(class v) (if (double? v) (Double/doubleToRawLongBits v) v)])
                              (catch Exception _ :invalid)))]
       (doseq [s [;; zero and sign
                  "0" "-0" "+0" "+5" "0.0" "-0.0"
                  ;; a leading zero reads an int as octal, but not a double
                  "00" "017" "-017" "08" "01.5" "00.0"
                  ;; the longest ints the fast path reads, and one digit more
                  "999999999999999999" "-999999999999999999" "1000000000000000000"
                  ;; long boundaries
                  "9223372036854775807" "-9223372036854775808"
                  "9223372036854775808" "-9223372036854775809"
                  ;; doubles
                  "1." "-1." "+1.5" "1234567890123456789012.5"
                  ;; formats read by the regex fallback
                  "1e5" "1.5e3" "1.5M" "5N" "0x1F" "-0X1f" "2r101" "36rZZ" "1/2" "-3/4"
                  ;; invalid numbers
                  "1.2.3" "1..2" "1-2" "1+" "1a" "0x" "1e" "1/"]]
         (is (= (read-result read-string s) (read-result e/parse-string s)) s)))))

(deftest at-separator-test
  (is (= '[foo (clojure.core/deref bar)]
         (e/parse-string "[foo@bar]" {:deref true})))
  (is (= '[1 (clojure.core/deref 2)]
         (e/parse-string "[1@2]" {:deref true}))))

(deftest string-delimiter-test
  (try (e/parse-string "\"")
       (catch #?(:clj Exception :cljs :default :cljd cljd.core/ExceptionInfo :cljr Exception) e
         (is (= {:type :edamame/error,
                 :row 1, :col 2,
                 :ex-kind :eof
                 :edamame/expected-delimiter "\"",
                 :edamame/opened-delimiter "\"",
                 :edamame/opened-delimiter-loc {:row 1, :col 1}}
                (ex-data e))))))

(defn source? [f]
  (re-matches #".*\.clj[cs]?$" (str f)))

#?(:cljd nil :clj
   (deftest self-parse-test
     (let [file-list (filter source? (map str (concat (file-seq (io/file "src"))
                                                      (file-seq (io/file "test")))))]
       (doseq [f file-list]
         (is (e/parse-string-all #?(:clj (slurp (io/file f))
                                    :cljs (str (readFileSync (join "src" "edamame" "impl" "parser.cljc")))
                                    :cljr (slurp f))
                                 {:read-cond :allow
                                  :features #{:clj :cljs}
                                  :all true
                                  :auto-resolve '{:current edamame.core}
                                  :readers (fn [_t]
                                             identity)})
             (str "failed parsing file: " f))))))

(deftest invalid-symbol-test
  (is (thrown-with-data?
       #"Invalid symbol: foo/bar/baz"
       {:row 1
        :col 1}
       (e/parse-string "foo/bar/baz"))))

#?(:cljd nil :clj
   (deftest read-cond-with-plain-pushback-rdr-rest
     (with-open [rdr (java.io.PushbackReader. (java.io.StringReader. "#?(:cljs 2 :clj 1)"))]
       (let [opts (e/normalize-opts {:all true
                                     :read-cond :allow
                                     :features #{:clj}})]
         (is (= 1 (e/parse-next rdr opts)))))))

(deftest auto-resolve-ns-test
  (is (= "[(ns foo (:require [clojure.set :as set])) :clojure.set/foo]"
         (str (e/parse-string-all "(ns foo (:require [clojure.set :as set])) ::set/foo" {:auto-resolve-ns true}))))
  (is (= "[(ns foo) :foo/dude]"
         (str (e/parse-string-all "(ns foo) ::dude" {:auto-resolve-ns true}))))
  (deflet
    (def rdr (e/reader "(ns foo (:require [clojure.set :as set])) ::set/foo ::quux/dude"))
    (def opts (e/normalize-opts {:auto-resolve-ns true
                                 :auto-resolve name}))
    (is (= "(ns foo (:require [clojure.set :as set]))" (str (e/parse-next rdr opts))))
    (is (= :clojure.set/foo (e/parse-next rdr opts)))
    (is (= :quux/dude (e/parse-next rdr opts))))
  (is
   (= '[(ns foo (:require [clojure.set :as set]))
        (quote clojure.set/foo)
        (quote x/foo) :clojure.set/foo]
      (e/parse-string-all "(ns foo (:require [clojure.set :as set])) `set/foo `x/foo `::set/foo"
                          {:auto-resolve-ns true :all true})))
  (testing "bare syntax-quoted symbol is qualified with the current ns"
    (is (= '[(ns foo) (quote foo/bar) (quote baz)]
           (e/parse-string-all "(ns foo) `bar 'baz"
                               {:auto-resolve-ns true :all true}))))
  (testing "refer'd syntax-quoted symbol is qualified with the referring ns"
    (is (= '[(ns foo (:require [clojure.set :refer [union]])) (quote clojure.set/union) (quote foo/bar)]
           (e/parse-string-all "(ns foo (:require [clojure.set :refer [union]])) `union `bar"
                               {:auto-resolve-ns true :all true})))
    (is (= '[(ns foo (:require [clojure.set :refer :all])) (quote foo/union)]
           (e/parse-string-all "(ns foo (:require [clojure.set :refer :all])) `union"
                               {:auto-resolve-ns true :all true}))))
  (testing "renamed refer'd symbol resolves via the renamed name only"
    (is (= '[(ns foo (:require [clojure.set :refer [union] :rename {union set-union}]))
             (quote clojure.set/union) (quote foo/union)]
           (e/parse-string-all "(ns foo (:require [clojure.set :refer [union] :rename {union set-union}])) `set-union `union"
                               {:auto-resolve-ns true :all true}))))
  (testing "method, constructor and dotted symbols are left as-is"
    (is (= '[(ns foo) (quote .toString) (quote foo.bar) (quote java.util.Date) (quote Bar.)]
           (e/parse-string-all "(ns foo) `.toString `foo.bar `java.util.Date `Bar."
                               {:auto-resolve-ns true :all true}))))
  (testing "imported classes qualify to the full classname"
    (is (= '[(ns foo (:import [java.util Date UUID] java.io.File))
             (quote java.util.Date) (quote java.io.File) (quote java.util.UUID.) (quote foo/Undefined)]
           (e/parse-string-all "(ns foo (:import [java.util Date UUID] java.io.File)) `Date `File `UUID. `Undefined"
                               {:auto-resolve-ns true :all true})))))

(deftest uneval-test
  (deflet
    (def parsed
      (e/parse-string "#_:foo [1 2 3]"
                      {:uneval (fn [{:keys [uneval next]}]
                                 (with-meta next {uneval true}))}))
    (is (= [1 2 3] parsed))
    (is (true? (:foo (meta parsed))))
    (is (nil? (e/parse-string "#_:foo" {:uneval identity})))))

#?(:cljd nil :clj
   (deftest map-set-test
     (is (= "{:a #{1 2 3 4 5 6 7 8 9 10}, :b 2, :c 3, :d 4, :e 5, :f 6, :h 7, :i 8, :j 9, :k 10, :l 11}" (str (e/parse-string "{:a #{1 2 3 4 5 6 7 8 9 10} :b 2 :c 3 :d 4 :e 5 :f 6 :h 7 :i 8 :j 9 :k 10 :l 11}"
                                                                                                                              {:map omap/ordered-map
                                                                                                                               :set oset/ordered-set}))))))
(deftest param-tags-meta
  (is (= '[String]
         (-> (e/parse-string "^[String] x")
             meta
             :param-tags))))

(deftest array-notation-test
  (is (= (symbol "byte/1") (e/parse-string "byte/1")))
  (is (= (symbol "byte/9") (e/parse-string "byte/9")))
  (is (thrown? #?(:cljd cljd.core/ExceptionInfo :default Exception) (e/parse-string "byte/0")))
  (is (thrown? #?(:cljd cljd.core/ExceptionInfo :default Exception) (e/parse-string "byte/11")))
  (is (thrown? #?(:cljd cljd.core/ExceptionInfo :default Exception) (e/parse-string "byte:/1")))
  (is (thrown? #?(:cljd cljd.core/ExceptionInfo :default Exception) (e/parse-string "byte/")))
  (is (thrown? #?(:cljd cljd.core/ExceptionInfo :default Exception) (e/parse-string "byte/1a"))))

(deftest issue-115-test
  (is (= {:type :edamame/error, :row 1, :col 3} (try (e/parse-string "{:}") (catch #?(:cljd cljd.core/ExceptionInfo :default Exception) e (ex-data e))))))

(deftest parse-ns-test
  (is (= '{:current foo, :meta nil
           :requires
           ({:as set, :require true, :lib clojure.set} {:as edn, :require true, :lib clojure.edn}
            {:require true, :lib clojure.core.async}
            {:require true, :lib clojure.walk}), :aliases {set clojure.set, edn clojure.edn},
           :imports ({:full-classname NoPackage, :package nil :classname NoPackage}
                     {:full-classname java.lang.Foo, :package java.lang :classname Foo}
                     {:full-classname java.lang.Bar, :package java.lang, :classname Bar}
                     {:full-classname java.lang.Baz, :package java.lang, :classname Baz})}
         (e/parse-ns-form '(ns foo (:require [clojure [set :as set]]
                                             [clojure.edn :as edn]
                                             [clojure.core.async]
                                             clojure.walk)
                               (:import NoPackage
                                        java.lang.Foo
                                        [java.lang Bar Baz])))))
  (testing ":use and :require-macros are included in :requires"
    (is (= '[a.b c.d e.f]
           (mapv :lib (:requires (e/parse-ns-form
                                  '(ns foo
                                     (:require [a.b])
                                     (:use c.d)
                                     (:require-macros [e.f])))))))))

;;;; Scratch

(comment
  (t/run-tests)
  #?(:clj
     (let [edn-string (slurp "deps.edn")]
       (time (dotimes [_ 10000]
               (e/parse-string edn-string))))))

(deftest issue-117-test
  (is (thrown-with-msg? #?(:cljd cljd.core/ExceptionInfo :default Exception) #"Invalid keyword: :::foo" (e/parse-string ":::foo" {:auto-resolve identity})))
  )

(deftest issue-132-suppress-read-test
  (is (tagged-literal? (e/parse-string "#dude 1" {:suppress-read true}))))

(deftest ratio-test
  (is (= #?(:clj 1/2 :cljr 1/2 :default 0.5) (e/parse-string "1/2")))
  (is (= #?(:clj -3/4 :cljr -3/4 :default -0.75) (e/parse-string "-3/4"))))

(deftest big-decimal-test
  (is (= #?(:clj 3.14M :cljr 3.14M :default 3.14) (e/parse-string "3.14M")))
  (is (== 3 (e/parse-string "3M"))))

(deftest big-int-test
  (is (= "-100" (str (e/parse-string "-100N"))))
  (is (= "100" (str (e/parse-string "100N")))))

(deftest octal-escape-test
  (is (= (str (char 0)) (e/parse-string "\"\\0\"")))
  (is (= (str (char 7)) (e/parse-string "\"\\7\""))))

(deftest newline-normalization-test
  (is (= "a\nb" (e/parse-string "\"a\r\nb\"")))
  (is (= "a\nb" (e/parse-string "\"a\rb\"")))
  (is (= 2 (:row (meta (second (e/parse-string-all "x\r\ny" {:location? symbol?}))))))
  (is (= 2 (:row (meta (second (e/parse-string-all "x\ry" {:location? symbol?}))))))
  (is (= "(+ 1\n2)" (:source (meta (e/parse-next (e/source-reader "(+ 1\r\n2)")
                                                 (e/normalize-opts {:source true :all true})))))))

(deftest syntax-quote-special-symbol-test
  (let [opts {:syntax-quote {:resolve-symbol #(symbol "user" (name %))}}]
    (testing "ns is special on cljs and cljd"
      (is (= '(quote #?(:clj user/ns :cljr user/ns :default ns))
             (e/parse-string "`ns" opts))))
    (is (= ''user/import* (e/parse-string "`import*" opts)))
    (is (= ''user/def* (e/parse-string "`def*" opts)))))

(deftest zero-literal-test
  (is (= 0 (e/parse-string "0")))
  (is (= 0 (e/parse-string "-0")))
  (is (= 0 (e/parse-string "+0")))
  (is (= [0 1 2] (e/parse-string "[0 1 2]"))))

#?(:cljd
   (deftest plain-reader-non-indexing-test
     (let [rdr (cljd-rt/string-push-back-reader "(+ 1 2) (+ 3 4)")
           opts (e/normalize-opts {:location? seq?})]
       (is (not (cljd-rt/indexing-reader? rdr)))
       (let [form (e/parse-next rdr opts)]
         (is (= '(+ 1 2) form))
         (is (nil? (meta form))))
       (let [ir (cljd-rt/indexing-push-back-reader rdr)]
         (is (cljd-rt/indexing-reader? ir))
         (let [form (e/parse-next ir opts)]
           (is (= '(+ 3 4) form))
           (is (= {:row 1 :col 9 :end-row 1 :end-col 16} (meta form))))))))
