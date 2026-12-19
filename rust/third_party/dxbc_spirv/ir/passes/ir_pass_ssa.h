#pragma once

#include <unordered_map>
#include <utility>
#include <vector>

#include "ir_pass_ssa_utils.h"

#include "../ir.h"
#include "../ir_builder.h"
#include "../ir_utils.h"

#include "../../util/util_hash.h"

namespace dxbc_spv::ir {

                                                                 
  
                                                                  
                                                               
                                                                     
class SsaConstructionPass {

public:

  SsaConstructionPass(Builder& builder);

  ~SsaConstructionPass();

  SsaConstructionPass             (const SsaConstructionPass&) = delete;
  SsaConstructionPass& operator = (const SsaConstructionPass&) = delete;

                   
  void runPass();

                                                                       
                                                                         
  bool resolveTrivialPhi();

                                                                           
                                                                          
  void insertExitPhi();

                                                        
  static void runPass(Builder& builder);

                                                                     
                                                                     
                                                                        
                            
  static bool runResolveTrivialPhiPass(Builder& builder);

  static void runInsertExitPhiPass(Builder& builder);

private:

  Builder& m_builder;

                     
  SsaDef m_block = { };

                      
                                                                    
                                                                      
  Container<SsaDef> m_metadata;

                               
  std::vector<std::pair<SsaDef, SsaDef>> m_phi;

                                                                       
                                                                           
  std::unordered_map<SsaPassTempKey, SsaDef> m_globalDefs;

  void resolveTempLoadStore();

  void removeTempDecls();

  Builder::iterator handleLabel(Builder::iterator op);

  Builder::iterator handleBlockTerminator(Builder::iterator op);

  Builder::iterator handlePhi(Builder::iterator op);

  Builder::iterator handleTmpLoad(Builder::iterator op);

  Builder::iterator handleTmpStore(Builder::iterator op);

  SsaDef lookupVariableInBlock(SsaDef block, SsaDef var);

  SsaDef getDefForVariable(SsaDef var);

  void insertDef(SsaDef block, SsaDef var, SsaDef def);

  SsaDef insertPhi(SsaDef block, SsaDef var);

  SsaDef evaluatePhi(SsaDef block, SsaDef phi);

  SsaDef findOnlyPredecessor(SsaDef block);

  SsaDef findContainingBlock(SsaDef def);

  SsaDef getOnlyUniquePhiOperand(SsaDef phi);

  SsaDef createExitPhi(SsaDef def, SsaDef block);

};




}
