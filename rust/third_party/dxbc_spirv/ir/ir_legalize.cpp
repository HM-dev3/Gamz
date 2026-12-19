#include "ir_legalize.h"

namespace dxbc_spv::ir {

void legalizeIr(ir::Builder& builder, const CompileOptions& options) {
                                          
  ir::ConvertControlFlowPass::runPass(builder);
  ir::CleanupControlFlowPass::runPass(builder);

  ir::FunctionCleanupPass::runResolveSharedTempPass(builder);
  ir::SsaConstructionPass::runPass(builder);

                                 
  ir::LowerMin16Pass::runPass(builder, options.min16Options);

                                                                          
  ir::ScalarizePass::runPass(builder, options.scalarizeOptions);

  while (true) {
    bool progress = false;
    progress |= ir::LowerConsumePass::runResolveCastChainsPass(builder);
    progress |= ir::ScalarizePass::runResolveRedundantCompositesPass(builder);

    if (!progress)
      break;
  }

                                                                              
                                                                             
                                                                                 
                                                                                 
                                                    
  if (ir::CleanupScratchPass::runPass(builder, options.scratchOptions)) {
    bool progress;

    do {
      progress = false;
      progress |= ir::ScalarizePass::runResolveRedundantCompositesPass(builder);
      progress |= ir::LowerConsumePass::runResolveCastChainsPass(builder);
    } while (progress);
  }

                                            
  ir::PropagateTypesPass::runPass(builder);

                                          
  ir::PropagateResourceTypesPass::runPass(builder, options.resourceOptions);
  ir::ConvertBufferKindPass::runPass(builder, options.bufferOptions);

                                                                
                                    
  ir::RemoveUnusedPass::runPass(builder);

                                                                         
  ir::LowerConsumePass::runLowerConsumePass(builder);

                                                                               
  ir::ArithmeticPass::runPropagateInvariancePass(builder);
  ir::ArithmeticPass::runEarlyLoweringPasses(builder, options.arithmeticOptions);

                                      
  bool derivativePassRun = false;

  while (true) {
    bool progress = false;

    progress |= ir::EvalCompileTimePass::runPass(builder, true);
    progress |= ir::ArithmeticPass::runPass(builder, options.arithmeticOptions);
    progress |= ir::ConditionPass::runPass(builder);
    progress |= ir::CsePass::runPass(builder, options.cseOptions);
    progress |= ir::CleanupControlFlowPass::runPass(builder);
    progress |= ir::SsaConstructionPass::runResolveTrivialPhiPass(builder);

                                                                
    if (!progress && !std::exchange(derivativePassRun, true)) {
      ir::SsaConstructionPass::runInsertExitPhiPass(builder);

      progress |= ir::EvalCompileTimePass::runPass(builder, false);
      progress |= ir::DescriptorIndexingPass::runPass(builder, options.descriptorIndexing);
      progress |= ir::BufferIndexingPass::runPass(builder, options.bufferIndexing);

                                                                          
                                                                          
                                               
      while (ir::DerivativePass::runPass(builder, options.derivativeOptions)) {
        progress = true;

        if (!ir::CsePass::runPass(builder, options.cseOptions))
          break;
      }

      ir::SsaConstructionPass::runResolveTrivialPhiPass(builder);
    }

    if (!progress)
      break;

    ir::RemoveUnusedPass::runPass(builder);
  }

  ir::ArithmeticPass::runLateLoweringPasses(builder, options.arithmeticOptions);
  ir::RemoveUnusedPass::runPass(builder);

                                                               
  while (ir::FunctionCleanupPass::runRemoveParameterPass(builder))
    continue;

                                                                             
                                                                              
  ir::RemoveUnusedPass::runPass(builder);
  ir::RemoveUnusedPass::runRemoveUnusedFloatModePass(builder);

                                                                             
  ir::SyncPass::runPass(builder, options.syncOptions);
}

}
