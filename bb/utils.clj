(ns utils
  (:require [clojure.string :as str]))

(def version-file "resources/EDAMAME_VERSION")

(defn format-version []
  (str/trim (slurp version-file)))

(defn bump-version []
  (let [[major minor release] (str/split (format-version) #"\.")]
    (spit version-file (str major "." minor "." (inc (parse-long release)) "\n"))))
