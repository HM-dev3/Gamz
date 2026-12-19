#pragma once

#include <iostream>

#include "../ir.h"
#include "../ir_builder.h"

#include "../../util/util_small_vector.h"

namespace dxbc_spv::ir {

                                                                  
  
                                
                                      
                                                                 
                                         
                                                                 
                                                                 
class CleanupControlFlowPass {

public:

  CleanupControlFlowPass(Builder& builder);

  ~CleanupControlFlowPass();

  CleanupControlFlowPass             (const CleanupControlFlowPass&) = delete;
  CleanupControlFlowPass& operator = (const CleanupControlFlowPass&) = delete;

                                                      
    
                                                                   
                                                            
  bool run();

                                                                   
                                                                      
                                                                     
  void removeUnusedFunctions(uint32_t candidateCount, const SsaDef* candidates);

                                                                
                                                                
  void resolveConditionalBranch(SsaDef branch);

                                                        
  static bool runPass(Builder& builder);

private:

  Builder& m_builder;

                                           
  util::small_vector<SsaDef,  16u> m_unusedFunctions;
  util::small_vector<SsaDef, 256u> m_unusedBlocks;

  std::pair<bool, Builder::iterator> handleFunction(Builder::iterator op);

  std::pair<bool, Builder::iterator> handleLabel(Builder::iterator op);

  std::pair<bool, Builder::iterator> handleBranchConditional(Builder::iterator op);

  std::pair<bool, Builder::iterator> handleSwitch(Builder::iterator op);

  bool removeUnusedFunctions();

  SsaDef removeFunction(SsaDef function);

  SsaDef removeFunctionCall(SsaDef call);

  bool isFunctionUsed(SsaDef function) const;

  bool removeUnusedBlocks();

  void removeBlockFromUnusedList(SsaDef block);

  SsaDef removeBlock(SsaDef block);

  SsaDef removeBlockTerminator(SsaDef block);

  void removeUnreachableBranches(SsaDef block);

  bool isMergeBlock(SsaDef block) const;

  bool isContinueBlock(SsaDef block) const;

  bool isBlockReachable(SsaDef block) const;

  bool isBlockUsed(SsaDef block) const;

  bool isBlockUsedInPhi(SsaDef def) const;

  Construct getConstructForBlock(SsaDef block) const;

};

}
