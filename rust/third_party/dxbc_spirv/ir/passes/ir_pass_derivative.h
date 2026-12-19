#pragma once

#include <optional>
#include <map>
#include <unordered_map>

#include "../ir.h"
#include "../ir_builder.h"
#include "../ir_divergence.h"
#include "../ir_dominance.h"

namespace dxbc_spv::ir {

                                                              
class DerivativePass {

public:

  struct Options {
                                                                            
                                                                               
    bool hoistNontrivialDerivativeOps = true;
                                                                             
                                                                              
                                                                              
                                                                  
    bool hoistNontrivialImplicitLodOps = false;
                                                                              
                                                                           
                                                                              
                                                                    
    bool hoistDescriptorLoads = true;
  };

  DerivativePass(Builder& builder, const Options& options);

  ~DerivativePass();

  DerivativePass             (const DerivativePass&) = delete;
  DerivativePass& operator = (const DerivativePass&) = delete;

                                                                                 
  bool run();

  static bool runPass(Builder& builder, const Options& options);

private:

  Builder&      m_builder;
  Options       m_options;

  ShaderStage   m_stage = { };

  struct DefBlockKey {
    SsaDef def    = { };
    SsaDef block  = { };

    bool operator == (const DefBlockKey& k) const { return def == k.def && block == k.block; }
    bool operator != (const DefBlockKey& k) const { return def != k.def && block != k.block; }
  };

  struct DefBlockHash {
    size_t operator () (const DefBlockKey& k) const {
      std::hash<SsaDef> hash;
      return util::hash_combine(hash(k.def), hash(k.block));
    }
  };

  std::optional<DominanceGraph>       m_dominance;
  std::optional<DivergenceAnalysis>   m_divergence;

  std::map<SsaDef, SsaDef>  m_opBlocks;

  void hoistInstruction(const Op& op, SsaDef block);

  void relocateInstructions();

  bool opRequiresQuadUniformControlFlow(const Op& op) const;

  bool canHoistDerivativeOp(const Op& derivOp, SsaDef dstBlock) const;

  bool isReadOnlyResource(const Op& op) const;

  bool derivativeIsZeroForArg(const Op& op) const;

};

}
