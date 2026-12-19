#pragma once

#include <iostream>

#include "dxbc_parser.h"

namespace dxbc_spv::dxbc {

                                
class Disassembler {

public:

  struct Options {
                                                
    bool indent = false;
                                                              
                                                               
                                                         
    bool lineNumbers = false;
  };

  explicit Disassembler(const Options& options, ShaderInfo info)
  : m_options(options), m_info(info) { }

                                                     
  void disassembleOp(std::ostream& stream, const Instruction& op);

                                               
  std::string disassembleOp(const Instruction& op);

private:

  Options     m_options = { };
  ShaderInfo  m_info = { };

  uint32_t    m_lineNumber = 0u;
  uint32_t    m_indentDepth = 0u;

  void disassembleOpcodeToken(std::ostream& stream, const Instruction& op) const;

  void disassemblePreciseMask(std::ostream& stream, const OpToken& token) const;

  void disassembleResourceDim(std::ostream& stream, const OpToken& token) const;

  void disassembleSampleControls(std::ostream& stream, const OpToken& token) const;

  void disassembleOpFlags(std::ostream& stream, const OpToken& token) const;

  bool disassembleEnumOperand(std::ostream& stream, const Instruction& op, uint32_t index) const;

  bool disassembleExtraOperand(std::ostream& stream, const Instruction& op, uint32_t index) const;

  void disassembleOperand(std::ostream& stream, const Instruction& op, const Operand& arg) const;

  void disassembleImmediate(std::ostream& stream, const Operand& arg) const;

  void emitLineNumber(std::ostream& stream);

  void emitIndentation(std::ostream& stream) const;

  void incrementIndentation();

  void decrementIndentation();

  static bool flipIndices(const Operand& operand);

  static bool opBeginsNestedBlock(const Instruction& op);

  static bool opEndsNestedBlock(const Instruction& op);

};

}
