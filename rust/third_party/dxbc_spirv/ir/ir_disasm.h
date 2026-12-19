#pragma once

#include <optional>
#include <string>
#include <sstream>
#include <unordered_map>

#include "ir_builder.h"
#include "ir_divergence.h"
#include "ir_dominance.h"

#include "../util/util_console.h"

namespace dxbc_spv::ir {

                                                     
                                              
class Disassembler {

public:

  struct Options {
                                                     
                                                
    bool useDebugNames = true;
                                                        
                                               
    bool useEnumNames = true;
                                                  
    bool resolveConstants = false;
                                              
    bool resolveDescriptorLoads = false;
                                                 
    bool showConstants = true;
                                                   
    bool showDebugNames = true;
                                                     
    bool sortDeclarative = true;
                                                    
    bool showDivergence = false;
                                           
    bool coloredOutput = false;
  };

  Disassembler(const Builder& builder, const Options& options);

  ~Disassembler();

                                                          
  void disassemble(std::ostream& stream) const;

                                                               
  void disassembleOp(std::ostream& stream, const Op& op) const;

                                                  
  std::string disassemble() const;

                                                       
  std::string disassembleOp(const Op& op) const;

private:

  const Builder& m_builder;
  Options m_options;

  std::optional<DominanceGraph>     m_dominance;
  std::optional<DivergenceAnalysis> m_divergence;

  std::unordered_map<SsaDef, std::string> m_debugNames;

  void resolveDebugNames();

  void disassembleDef(std::ostream& stream, SsaDef def) const;

  void disassembleOperandDef(std::ostream& stream, const Op& op, uint32_t index) const;

  void disassembleOperandLiteral(std::ostream& stream, const Op& op, uint32_t index) const;

  util::ConsoleState scopedColor(std::ostream& stream, uint32_t fg, uint32_t effect = 0u) const;

  static size_t countChars(const std::string& str);

  static uint32_t normalizeOpCodeOrder(OpCode op);

  static char getDivergenceScopeChar(Scope scope);

};

}
