#pragma once

#include <optional>

#include "../ir.h"
#include "../ir_builder.h"
#include "../ir_dominance.h"

namespace dxbc_spv::ir {

class CleanupScratchPass {

public:

  struct Options {
                                                                        
                                                                       
                                                                      
                                                                        
    bool enableBoundChecking = true;
                                                                      
    bool resolveCbvCopy = true;
                                                          
    bool resolveLdsCopy = true;
                                                                   
                                                                       
    bool unpackConstantIndexedArrays = true;
                                                                
                                            
    bool unpackSmallArrays = true;
                                                                       
                                                                       
                                                                       
    uint32_t maxUnpackedDynamicLoadArraySize = 8u;
    uint32_t maxUnpackedDynamicStoreArraySize = 2u;
                                                    
    uint32_t maxUnpackedConstantArraySize = 4u;
  };

  CleanupScratchPass(Builder& builder, const Options& options);

  ~CleanupScratchPass();

  CleanupScratchPass             (const CleanupScratchPass&) = delete;
  CleanupScratchPass& operator = (const CleanupScratchPass&) = delete;

                                                                        
                                                                      
                                                                 
  bool propagateCbvScratchCopies();

  static bool runResolveCbvToScratchCopyPass(Builder& builder, const Options& options);

                                                                        
                                                                        
                                    
  bool promoteConstantScratchToConstantArray();

  static bool runPromoteConstantScratchToConstantArrayPass(Builder& builder, const Options& options);

                                                                           
                                                                              
  bool unpackArrays();

  static bool runUnpackArrayPass(Builder& builder, const Options& options);

                                                                       
                                                                             
  bool enableBoundChecking();

  static bool runBoundCheckingPass(Builder& builder, const Options& options);

                                           
  static bool runPass(Builder& builder, const Options& options);

private:

  Builder&  m_builder;
  Options   m_options = { };

  Container<SsaDef> m_functionsForDef;

  struct CbvInfo {
    SsaDef cbv = { };
    SsaDef cbvIndex = { };
    SsaDef cbvOffset = { };
    uint32_t cbvComponent = { };
  };

  struct IndexInfo {
    SsaDef indexDef = { };
    uint32_t index = 0u;
    uint32_t component = 0u;
  };

  struct EqualRange {
    uint64_t value = 0u;
    uint32_t index = 0u;
    uint32_t count = 0u;
  };

  bool promoteScratchToConstant(SsaDef def);

  bool promoteScratchCbvCopy(SsaDef def);

  bool promoteScratchLdsCopy(SsaDef def);

  CbvInfo getCbvCopyMapping(const Op& op);

  SsaDef emitScratchCbvFunction(SsaDef def, const CbvInfo& baseStore, uint32_t baseIndex, uint32_t storeMask);

  SsaDef extractCbvArrayIndex(const Op& op);

  SsaDef extractCbvComponent(const Op& op);

  bool hasConstantIndexOffset(SsaDef baseIndex, SsaDef index, uint32_t offset) const;

  bool tryUnpackArray(SsaDef def);

  bool unpackArray(SsaDef def);

  void rewriteConstantLoadToSelect(const Op& loadOp);

  void rewriteScratchLoadToTemp(const Op& loadOp, size_t tempCount, const SsaDef* temps);

  void rewriteScratchStoreToTemp(const Op& storeOp, size_t tempCount, const SsaDef* temps);

  void determineFunctionForDefs();

  bool boundCheckScratchArray(SsaDef def);

  bool boundCheckConstantArray(SsaDef def);

  Builder::iterator rewriteBoundCheckedConstant(const Op& op);

  std::pair<SsaDef, uint64_t> extractBaseAndOffset(const Op& op) const;

  std::string getScratchCbvFunctionName(SsaDef def) const;

  bool allStoreIndicesConstant(SsaDef def) const;

  bool allLoadIndicesConstant(SsaDef def) const;

  bool isConstantIndex(const Op& op) const;

  IndexInfo extractConstantIndex(const Op& op) const;

  bool storesDominateLoads(const SsaDef* storeA, const SsaDef* storeB, const SsaDef* loadA, const SsaDef* loadB) const;

};

}
