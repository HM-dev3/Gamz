#pragma once

#include "ir.h"
#include "ir_builder.h"

#include "./passes/ir_pass_arithmetic.h"
#include "./passes/ir_pass_buffer_indexing.h"
#include "./passes/ir_pass_buffer_kind.h"
#include "./passes/ir_pass_cfg_cleanup.h"
#include "./passes/ir_pass_cfg_convert.h"
#include "./passes/ir_pass_conditions.h"
#include "./passes/ir_pass_cse.h"
#include "./passes/ir_pass_derivative.h"
#include "./passes/ir_pass_descriptor_indexing.h"
#include "./passes/ir_pass_eval.h"
#include "./passes/ir_pass_function.h"
#include "./passes/ir_pass_lower_consume.h"
#include "./passes/ir_pass_lower_min16.h"
#include "./passes/ir_pass_propagate_resource_types.h"
#include "./passes/ir_pass_propagate_types.h"
#include "./passes/ir_pass_remove_unused.h"
#include "./passes/ir_pass_scalarize.h"
#include "./passes/ir_pass_scratch.h"
#include "./passes/ir_pass_ssa.h"
#include "./passes/ir_pass_sync.h"

namespace dxbc_spv::ir {

                                       
struct CompileOptions {
                                     
  ir::CleanupScratchPass::Options scratchOptions = { };
                                                          
                                                    
  ir::ArithmeticPass::Options arithmeticOptions = { };
                                                         
                                                       
                                      
  ir::LowerMin16Pass::Options min16Options = { };
                                                        
                                                         
                                                       
                                  
  ir::PropagateResourceTypesPass::Options resourceOptions = { };
                                                                    
  ir::ConvertBufferKindPass::Options bufferOptions = { };
                                                         
                                                               
  ir::ScalarizePass::Options scalarizeOptions = { };
                                             
  ir::SyncPass::Options syncOptions = { };
                                       
  ir::DerivativePass::Options derivativeOptions = { };
                                                 
  ir::CsePass::Options cseOptions = { };
                                                
  ir::DescriptorIndexingPass::Options descriptorIndexing = { };
                                            
  ir::BufferIndexingPass::Options bufferIndexing = {};
};

                                                                           
void legalizeIr(ir::Builder& builder, const CompileOptions& options);

}
