#pragma once

#include "ir_builder.h"
#include "ir_container.h"
#include "ir_utils.h"

namespace dxbc_spv::ir {

                       
class DominanceGraph {

public:

  explicit DominanceGraph(const Builder& builder);

  ~DominanceGraph();

                                                 
  bool dominates(SsaDef a, SsaDef b) const;

                                                         
                                
  bool strictlyDominates(SsaDef a, SsaDef b) const;

                                                      
  bool postDominates(SsaDef a, SsaDef b) const;

                                                  
                                            
  bool strictlyPostDominates(SsaDef a, SsaDef b) const;

                                                            
                                                     
  SsaDef getImmediateDominator(SsaDef def) const;

                                                                      
                                                                     
                                          
  SsaDef getImmediatePostDominator(SsaDef def) const;

                                                                 
                                                             
                                                               
                         
  bool defDominates(SsaDef a, SsaDef b) const;

                                                       
  SsaDef getClosestCommonDominator(SsaDef a, SsaDef b) const;

                                                  
  SsaDef getBlockForDef(SsaDef def) const {
    return m_nodeInfos[def].blockDef;
  }

  void setBlockForDef(SsaDef def, SsaDef block) {
    dxbc_spv_assert(!block || m_builder.getOp(block).getOpCode() == OpCode::eLabel);
    m_nodeInfos[def].blockDef = block;
  }

                                                         
  SsaDef getBlockTerminator(SsaDef def) const {
    dxbc_spv_assert(m_builder.getOp(def).getOpCode() == OpCode::eLabel);
    return m_nodeInfos[def].block.terminator;
  }

private:

  struct NodeInfo {
                                                     
    SsaDef blockDef = { };

    struct {
                                   
      SsaDef terminator = { };
                                                 
                                          
      SsaDef immDom = { };
                                                 
                                   
      SsaDef immPostDom = { };
                                           
      uint32_t index = 0u;
    } block;
  };

  struct BlockInfo {
    SsaDef block = { };
    uint32_t predIndex = 0u;
    uint32_t predCount = 0u;
    uint32_t succIndex = 0u;
    uint32_t succCount = 0u;
  };

  const Builder& m_builder;

  std::vector<BlockInfo> m_blocks;

  std::vector<SsaDef> m_startNodes;
  std::vector<SsaDef> m_exitNodes;

  std::vector<uint64_t> m_bitMaskDom;
  std::vector<uint64_t> m_bitMaskPostDom;

  std::vector<uint32_t> m_links;

  size_t m_nodeCount = 0u;
  size_t m_maskCount = 0u;

                                                                      
                                                                       
                                                              
  Container<NodeInfo> m_nodeInfos;

  void initLinks();

  void initDominators();

  void computeDominators();

  void computePostDominators();

  SsaDef findImmediateDominator(SsaDef node);

  SsaDef findImmediatePostDominator(SsaDef node);

  int32_t findImmediateDominatorBit(const uint64_t* masks, uint32_t node) const;

  bool isDominatorBit(const uint64_t* masks, uint32_t base, uint32_t node) const;

  void initDominanceMask(uint64_t* masks, uint32_t node);

  bool mergeDominanceMasks(uint64_t* masks, uint32_t base, uint32_t node);

  std::pair<size_t, uint64_t> computeMaskIndex(uint32_t node) const;

  size_t computeBaseIndex(uint32_t node) const;

  size_t computeNodeIndex(size_t maskIndex, uint64_t mask) const;

  bool blockHasPredecessors(SsaDef block) const;

};

}
