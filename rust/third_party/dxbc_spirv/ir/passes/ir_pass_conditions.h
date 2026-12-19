#pragma once

#include <optional>
#include <unordered_map>

#include "../ir.h"
#include "../ir_builder.h"

namespace dxbc_spv::ir {

                                                                               
class ConditionPass {
  static constexpr size_t MaxRecursionDepth = 64;
public:

  ConditionPass(Builder& builder);

  ~ConditionPass();

  ConditionPass             (const ConditionPass&) = delete;
  ConditionPass& operator = (const ConditionPass&) = delete;

  bool run();

  static bool runPass(Builder& builder);

                                                                          
                                                                        
                               
                                                                              
  static bool evaluateBooleanAnd(const Builder& builder, const Op& a, const Op& b);

private:

  struct Condition {
    SsaDef  def   = {};
    bool    value = false;
  };

  struct CompareRange {
    SsaDef    def = {};
    bool      isOnlyUse = false;
    uint64_t  min = -1;
    uint64_t  max =  0;

    bool isValid() const;

    std::optional<CompareRange> merge(const CompareRange& other) const;
  };

  Builder& m_builder;

  std::unordered_map<SsaDef, std::optional<bool>> m_boolOps;

  std::optional<bool> evaluateBoolExpression(const Op& expr, size_t count, const Condition* conditions, size_t depth);

  SsaDef evaluateBool(const Op& expr, size_t count, const Condition* conditions);

  SsaDef evaluateSelect(const Op& expr, size_t count, const Condition* conditions, size_t depth);

  SsaDef evaluateBitOr(const Op& expr, size_t count, const Condition* conditions, size_t depth);

  SsaDef evaluateOp(const Op& expr, size_t count, const Condition* conditions, size_t depth);

  SsaDef rewriteOp(const Op& base, const Op& expr, size_t count, const Condition* conditions, size_t depth);

  std::pair<bool, Builder::iterator> handleSelect(Builder::iterator op);

  std::pair<bool, Builder::iterator> handleBooleanOp(Builder::iterator op);

  std::pair<bool, Builder::iterator> resolveRangeCompare(Builder::iterator op);

  std::optional<bool> cacheBoolExpression(SsaDef def, std::optional<bool> result);

  SsaDef rewriteDef(SsaDef oldDef, SsaDef newDef);

  CompareRange makeCompareRange(const Op& op) const;

  Condition makeCondition(const Op& cond, bool value) const;

  bool contradicts(const Op& a, const Op& b) const;

};

}
